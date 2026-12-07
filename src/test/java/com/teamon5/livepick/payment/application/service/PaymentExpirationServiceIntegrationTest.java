package com.teamon5.livepick.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.msa.common.event.EventJson;
import com.teamon5.livepick.payment.application.dto.PaymentCanceledEvent;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentOutboxEventRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@Import({PaymentExpirationServiceImpl.class, PaymentRepositoryImpl.class,
    PaymentEventPublishServiceImpl.class, PaymentOutboxEventRepositoryImpl.class})
class PaymentExpirationServiceIntegrationTest extends MySqlIntegrationTest {

  private static final LocalDateTime ORDERED_AT =
      LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).minusMinutes(1);
  private static final LocalDateTime EXPIRES_AT = ORDERED_AT.plus(Payment.PAYMENT_WINDOW);

  @Autowired
  private PaymentExpirationService expirationService;

  @Autowired
  private PaymentRepository paymentRepository;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  private Payment payment;

  @BeforeEach
  void setUp() {
    payment = paymentRepository.save(Payment.create(UUID.randomUUID(), UUID.randomUUID(), "머그",
        58_000L, ORDERED_AT));
  }

  @Test
  void 만료_시각이_된_READY_결제는_EXPIRED로_바꾸고_PaymentCanceled를_남긴다() {
    assertThat(expirationService.expire(payment.getPaymentUuid(), EXPIRES_AT)).isTrue();

    assertThat(jdbcTemplate.queryForMap(
        "SELECT status, canceled_at, canceled_amount FROM payments WHERE payment_uuid = ?",
        payment.getPaymentUuid().toString()))
        .containsEntry("status", "EXPIRED")
        .containsEntry("canceled_amount", 0L);
    assertThat(jdbcTemplate.queryForObject(
        "SELECT event_type FROM payment_outbox WHERE aggregate_uuid = ?", String.class,
        payment.getPaymentUuid().toString())).isEqualTo("PaymentCanceled");
    PaymentCanceledEvent event = EventJson.fromJson(jdbcTemplate.queryForObject(
        "SELECT payload FROM payment_outbox WHERE aggregate_uuid = ?", String.class,
        payment.getPaymentUuid().toString()), PaymentCanceledEvent.class).payload();
    assertThat(event.paymentUuid()).isEqualTo(payment.getPaymentUuid().toString());
    assertThat(event.orderUuid()).isEqualTo(payment.getOrderUuid().toString());
    assertThat(event.cancelRequestUuid()).isNull();
    assertThat(event.cancelType()).isEqualTo("FULL");
    assertThat(event.orderItemUuids()).isEmpty();
    assertThat(event.canceledAmount()).isZero();
    assertThat(event.reason()).isEqualTo("EXPIRED");
    assertThat(event.canceledAt()).isEqualTo(EXPIRES_AT.atZone(ZoneId.systemDefault())
        .toInstant());
  }

  @Test
  void 만료_전이면_바꾸지_않는다() {
    assertThat(expirationService.expire(payment.getPaymentUuid(), EXPIRES_AT.minusNanos(1000)))
        .isFalse();

    assertThat(status()).isEqualTo("READY");
    assertThat(outboxCount()).isZero();
  }

  @Test
  void 승인_중인_결제는_만료시키지_않는다() {
    payment.startApproval("pk-" + UUID.randomUUID(), payment.getAmount(), ORDERED_AT);
    paymentRepository.save(payment);

    assertThat(expirationService.expire(payment.getPaymentUuid(), EXPIRES_AT.plusHours(1)))
        .isFalse();

    assertThat(status()).isEqualTo("PROCESSING");
    assertThat(outboxCount()).isZero();
  }

  @Test
  void 이미_만료된_결제를_다시_만료시키지_않는다() {
    expirationService.expire(payment.getPaymentUuid(), EXPIRES_AT);

    assertThat(expirationService.expire(payment.getPaymentUuid(), EXPIRES_AT.plusMinutes(1)))
        .isFalse();

    assertThat(outboxCount()).isOne();
  }

  @Test
  void 없는_결제는_건너뛴다() {
    assertThat(expirationService.expire(UUID.randomUUID(), EXPIRES_AT)).isFalse();
  }

  private String status() {
    return jdbcTemplate.queryForObject("SELECT status FROM payments WHERE payment_uuid = ?",
        String.class, payment.getPaymentUuid().toString());
  }

  private long outboxCount() {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM payment_outbox WHERE aggregate_uuid = ?", Long.class,
        payment.getPaymentUuid().toString());
  }
}
