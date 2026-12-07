package com.teamon5.livepick.support;

import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.MountableFile;

// 실제 MySQL과 운영 DDL(CHECK·유니크·FK 제약)로 동작을 확인하는 통합 테스트의 기반 클래스다.
// 컨테이너는 JVM에서 한 번만 띄워 모든 통합 테스트가 공유하고, 종료는 Testcontainers가 맡는다.
// 동시성 테스트의 각 스레드가 직접 커밋해야 하므로 테스트 메서드를 트랜잭션으로 감싸지 않는다.
// 테스트끼리 데이터가 겹치지 않도록 매번 새 UUID로 데이터를 만든다.
// @Import 조합마다 컨텍스트와 커넥션 풀이 따로 캐시되므로, 기본 접속 한도(151)를 넘지 않게 늘려 둔다.
@DataJpaTest
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ActiveProfiles("test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public abstract class MySqlIntegrationTest {

  private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
      .withDatabaseName("order_db")
      .withCopyFileToContainer(MountableFile.forHostPath("docs/order_db_ddl.sql"),
          "/docker-entrypoint-initdb.d/01-order_db_ddl.sql")
      .withCopyFileToContainer(MountableFile.forHostPath("docs/payment_db_ddl.sql"),
          "/docker-entrypoint-initdb.d/02-payment_db_ddl.sql")
      .withCommand("--max_connections=500");

  static {
    MYSQL.start();
  }

  @DynamicPropertySource
  static void mysqlProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
    registry.add("spring.datasource.username", MYSQL::getUsername);
    registry.add("spring.datasource.password", MYSQL::getPassword);
    registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
  }
}
