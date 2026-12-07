package com.teamon5.livepick.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventJson;
import com.msa.common.event.EventPayload;
import com.teamon5.livepick.payment.application.dto.PaymentApprovedEvent;
import com.teamon5.livepick.payment.application.dto.PaymentCancelFailedEvent;
import com.teamon5.livepick.payment.application.dto.PaymentCanceledEvent;
import com.teamon5.livepick.payment.application.dto.PaymentFailedEvent;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentOutboxEventRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentTransactionRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Import({PaymentRepositoryImpl.class, PaymentTransactionRepositoryImpl.class,
    PaymentOutboxEventRepositoryImpl.class, PaymentEventPublishServiceImpl.class})
class PaymentEventPublishServiceImplTest extends MySqlIntegrationTest {

  private static final Instant AT = Instant.now().truncatedTo(ChronoUnit.MICROS);

  @Autowired
  private PaymentEventPublishService publishService;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @ParameterizedTest
  @MethodSource("payloads")
  void 결제_이벤트를_봉투_JSON으로_payment_events_토픽에_결제_키로_저장한다(
      EventPayload payload, Class<? extends EventPayload> type) {
    new TransactionTemplate(transactionManager)
        .executeWithoutResult(status -> publishService.publish(payload));

    Map<String, Object> row = jdbcTemplate.queryForMap(
        "SELECT event_id, event_type, aggregate_type, topic, status, payload"
            + " FROM payment_outbox WHERE aggregate_uuid = ?", payload.aggregateUuid());
    assertThat(row).containsEntry("event_type", payload.eventType())
        .containsEntry("aggregate_type", "PAYMENT")
        .containsEntry("topic", "payment.events")
        .containsEntry("status", "PENDING");
    EventEnvelope<? extends EventPayload> envelope =
        EventJson.fromJson((String) row.get("payload"), type);
    assertThat(envelope.eventId()).isEqualTo(row.get("event_id"));
    assertThat(envelope.payload()).isEqualTo(payload);
  }

  @Test
  void 트랜잭션이_롤백되면_이벤트도_남지_않는다() {
    PaymentApprovedEvent payload = approved();

    new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
      publishService.publish(payload);
      status.setRollbackOnly();
    });

    assertThat(countByAggregate(payload.paymentUuid())).isZero();
  }

  @Test
  void 호출한_쪽_트랜잭션이_없으면_저장하지_않고_실패한다() {
    PaymentApprovedEvent payload = approved();

    assertThatThrownBy(() -> publishService.publish(payload))
        .isInstanceOf(IllegalTransactionStateException.class);
    assertThat(countByAggregate(payload.paymentUuid())).isZero();
  }

  private long countByAggregate(String aggregateUuid) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM payment_outbox WHERE aggregate_uuid = ?", Long.class,
        aggregateUuid);
  }

  static Stream<Object[]> payloads() {
    return Stream.of(
        new Object[] {approved(), PaymentApprovedEvent.class},
        new Object[] {new PaymentFailedEvent(uuid(), uuid(), "REJECT_CARD_COMPANY",
            "카드사 거절", AT), PaymentFailedEvent.class},
        new Object[] {new PaymentCanceledEvent(uuid(), uuid(), null, "FULL", List.of(), 0L,
            "EXPIRED", AT), PaymentCanceledEvent.class},
        new Object[] {new PaymentCancelFailedEvent(uuid(), uuid(), uuid(),
            "PARTIAL_CANCEL_NOT_SUPPORTED", null, AT), PaymentCancelFailedEvent.class});
  }

  private static PaymentApprovedEvent approved() {
    return new PaymentApprovedEvent(uuid(), uuid(), 58_000L, "카드", AT);
  }

  private static String uuid() {
    return UUID.randomUUID().toString();
  }
}
