package com.teamon5.livepick;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.mysql.MySQLContainer;

// db/migration 이 어떤 상태의 DB에서 돌아도 결과 스키마가 docs DDL과 같은지 확인한다.
// 운영 설정(baseline-on-migrate, baseline-version 0)과 같은 조건으로 Flyway를 실행한다.
class FlywayMigrationTest {

  private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
      .withUsername("root")
      .withPassword("test");

  private static final String EXPECTED = "expected_db";

  @BeforeAll
  static void setUp() throws SQLException {
    MYSQL.start();
    createDatabase(EXPECTED);
    applyDocsDdl(EXPECTED);
  }

  @Test
  @DisplayName("빈 DB는 V1·V2로 docs DDL과 같은 스키마가 된다")
  void emptyDatabase() throws SQLException {
    createDatabase("empty_db");

    MigrateResult result = migrate("empty_db");

    assertThat(result.migrationsExecuted).isEqualTo(2);
    assertThat(schemaOf("empty_db")).isEqualTo(schemaOf(EXPECTED));
  }

  @Test
  @DisplayName("이력 없이 이전 스키마만 있는 DB는 빠진 테이블·컬럼만 추가된다")
  void legacyDatabase() throws SQLException {
    createDatabase("legacy_db");
    applyDocsDdl("legacy_db");
    execute("legacy_db",
        "ALTER TABLE orders DROP COLUMN cancel_reason",
        "ALTER TABLE payment_transactions DROP COLUMN next_reconcile_at",
        "ALTER TABLE payment_transactions DROP COLUMN reconcile_count",
        "DROP TABLE order_returns",
        "DROP TABLE payment_pending_cancels");
    execute("legacy_db", "INSERT INTO order_processed_events (event_id, event_type)"
        + " VALUES ('00000000-0000-4000-8000-000000000001', 'OrderPaid')");

    MigrateResult result = migrate("legacy_db");

    assertThat(result.migrationsExecuted).isEqualTo(2);
    assertThat(schemaOf("legacy_db")).isEqualTo(schemaOf(EXPECTED));
    assertThat(count("legacy_db", "order_processed_events")).isEqualTo(1);
  }

  @Test
  @DisplayName("이미 최신 스키마인 DB는 바뀌지 않고, 다시 실행하면 할 일이 없다")
  void currentDatabaseTwice() throws SQLException {
    createDatabase("current_db");
    applyDocsDdl("current_db");

    MigrateResult first = migrate("current_db");
    MigrateResult second = migrate("current_db");

    assertThat(first.migrationsExecuted).isEqualTo(2);
    assertThat(second.migrationsExecuted).isZero();
    assertThat(schemaOf("current_db")).isEqualTo(schemaOf(EXPECTED));
  }

  private static MigrateResult migrate(String database) {
    return Flyway.configure()
        .dataSource(url(database), MYSQL.getUsername(), MYSQL.getPassword())
        .locations("classpath:db/migration")
        .baselineOnMigrate(true)
        .baselineVersion("0")
        .load()
        .migrate();
  }

  private static void createDatabase(String database) throws SQLException {
    execute("", "CREATE DATABASE " + database
        + " DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_unicode_ci");
  }

  private static void applyDocsDdl(String database) throws SQLException {
    try (Connection connection = connect(database)) {
      ScriptUtils.executeSqlScript(connection, utf8("docs/order_db_ddl.sql"));
      ScriptUtils.executeSqlScript(connection, utf8("docs/payment_db_ddl.sql"));
    }
  }

  private static EncodedResource utf8(String path) {
    return new EncodedResource(new FileSystemResource(path), StandardCharsets.UTF_8);
  }

  private static void execute(String database, String... sqls) throws SQLException {
    try (Connection connection = connect(database);
        Statement statement = connection.createStatement()) {
      for (String sql : sqls) {
        statement.execute(sql);
      }
    }
  }

  private static long count(String database, String table) throws SQLException {
    try (Connection connection = connect(database);
        Statement statement = connection.createStatement();
        ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
      rows.next();
      return rows.getLong(1);
    }
  }

  // 컬럼(타입·NULL·기본값·코멘트), 인덱스, 제약 조건. Flyway 이력 테이블은 뺀다.
  private static List<String> schemaOf(String database) throws SQLException {
    List<String> schema = new ArrayList<>();
    schema.addAll(rows(database, "SELECT CONCAT_WS('|', table_name, column_name, column_type,"
        + " is_nullable, IFNULL(column_default, 'NULL'), column_comment)"
        + " FROM information_schema.columns WHERE table_schema = ?"
        + " AND table_name <> 'flyway_schema_history' ORDER BY table_name, column_name"));
    schema.addAll(rows(database, "SELECT CONCAT_WS('|', table_name, index_name, seq_in_index,"
        + " column_name, non_unique) FROM information_schema.statistics WHERE table_schema = ?"
        + " AND table_name <> 'flyway_schema_history'"
        + " ORDER BY table_name, index_name, seq_in_index"));
    schema.addAll(rows(database, "SELECT CONCAT_WS('|', table_name, constraint_name,"
        + " constraint_type) FROM information_schema.table_constraints WHERE table_schema = ?"
        + " AND table_name <> 'flyway_schema_history' ORDER BY table_name, constraint_name"));
    return schema;
  }

  private static List<String> rows(String database, String sql) throws SQLException {
    List<String> rows = new ArrayList<>();
    try (Connection connection = connect("");
        var statement = connection.prepareStatement(sql)) {
      statement.setString(1, database);
      try (ResultSet result = statement.executeQuery()) {
        while (result.next()) {
          rows.add(result.getString(1));
        }
      }
    }
    return rows;
  }

  private static Connection connect(String database) throws SQLException {
    return DriverManager.getConnection(url(database), MYSQL.getUsername(), MYSQL.getPassword());
  }

  private static String url(String database) {
    return "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306) + "/" + database;
  }
}
