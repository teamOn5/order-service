package com.teamon5.livepick.orderevent.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventJson;
import com.teamon5.livepick.orderevent.application.dto.AppliedCoupon;
import com.teamon5.livepick.orderevent.application.dto.OrderCreatedEvent;
import com.teamon5.livepick.orderevent.application.dto.OrderItemLine;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Import({OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderEventPublishServiceImplTest extends MySqlIntegrationTest {

  @Autowired
  private OrderEventPublishService publishService;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 트랜잭션_안에서_이벤트를_봉투_JSON으로_order_events_토픽에_저장한다() {
    OrderCreatedEvent payload = payload(UUID.randomUUID());

    new TransactionTemplate(transactionManager)
        .executeWithoutResult(status -> publishService.publish(payload));

    Map<String, Object> row = jdbcTemplate.queryForMap(
        "SELECT event_id, event_type, aggregate_type, topic, status, payload FROM order_outbox"
            + " WHERE aggregate_uuid = ?", payload.orderUuid());
    assertThat(row).containsEntry("event_type", "OrderCreated")
        .containsEntry("aggregate_type", "ORDER")
        .containsEntry("topic", "order.events")
        .containsEntry("status", "PENDING");
    EventEnvelope<OrderCreatedEvent> envelope =
        EventJson.fromJson((String) row.get("payload"), OrderCreatedEvent.class);
    assertThat(envelope.eventId()).isEqualTo(row.get("event_id"));
    assertThat(envelope.aggregateUuid()).isEqualTo(payload.orderUuid());
    assertThat(envelope.payload()).isEqualTo(payload);
  }

  @Test
  void 트랜잭션이_롤백되면_이벤트도_남지_않는다() {
    OrderCreatedEvent payload = payload(UUID.randomUUID());

    new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
      publishService.publish(payload);
      status.setRollbackOnly();
    });

    assertThat(countByAggregate(payload.orderUuid())).isZero();
  }

  @Test
  void 호출한_쪽_트랜잭션이_없으면_저장하지_않고_실패한다() {
    OrderCreatedEvent payload = payload(UUID.randomUUID());

    assertThatThrownBy(() -> publishService.publish(payload))
        .isInstanceOf(IllegalTransactionStateException.class);
    assertThat(countByAggregate(payload.orderUuid())).isZero();
  }

  private long countByAggregate(String aggregateUuid) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM order_outbox WHERE aggregate_uuid = ?", Long.class, aggregateUuid);
  }

  private static OrderCreatedEvent payload(UUID orderUuid) {
    String shopUuid = UUID.randomUUID().toString();
    return new OrderCreatedEvent(orderUuid.toString(), "ORD20261204100000123456",
        UUID.randomUUID().toString(), "DIRECT", "울 니트", 20_000L, 1_000L, 3_000L, 22_000L,
        List.of(new OrderItemLine(UUID.randomUUID().toString(), shopUuid,
            UUID.randomUUID().toString(), null, 1, 20_000L, 20_000L, 1_000L, "PRODUCT_PAGE",
            null, null)),
        List.of(new AppliedCoupon(UUID.randomUUID().toString(), UUID.randomUUID().toString(),
            shopUuid, 1_000L)),
        Instant.now().truncatedTo(ChronoUnit.MICROS));
  }
}
