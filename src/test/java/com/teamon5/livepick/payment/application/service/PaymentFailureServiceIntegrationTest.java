package com.teamon5.livepick.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.event.EventJson;
import com.teamon5.livepick.payment.application.dto.PaymentFailedEvent;
import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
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

@Import({PaymentFailureServiceImpl.class, PaymentRepositoryImpl.class,
    PaymentEventPublishServiceImpl.class, PaymentOutboxEventRepositoryImpl.class})
class PaymentFailureServiceIntegrationTest extends MySqlIntegrationTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final LocalDateTime NOW = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

  @Autowired
  private PaymentFailureService failureService;

  @Autowired
  private PaymentRepository paymentRepository;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  private Payment payment;

  @BeforeEach
  void setUp() {
    payment = paymentRepository.save(Payment.create(UUID.randomUUID(), ACCOUNT, "머그",
        58_000L, NOW.minusMinutes(1)));
  }

  @Test
  void 사용자가_결제창을_닫으면_다시_결제할_수_있게_READY로_두고_이벤트를_내지_않는다() {
    Payment result = fail("PAY_PROCESS_CANCELED", "사용자에 의해 결제가 취소되었습니다.");

    assertThat(result.getStatus()).isEqualTo(PaymentStatus.READY);
    assertThat(status()).isEqualTo("READY");
    assertThat(outboxCount()).isZero();
  }

  @Test
  void 그_밖의_실패는_FAILED로_확정하고_PaymentFailed를_남긴다() {
    Payment result = fail("PAY_PROCESS_ABORTED", "결제가 중단되었습니다.");

    assertThat(result.getStatus()).isEqualTo(PaymentStatus.FAILED);
    assertThat(jdbcTemplate.queryForMap(
        "SELECT status, fail_code, fail_message FROM payments WHERE payment_uuid = ?",
        payment.getPaymentUuid().toString()))
        .containsEntry("status", "FAILED")
        .containsEntry("fail_code", "PAY_PROCESS_ABORTED")
        .containsEntry("fail_message", "결제가 중단되었습니다.");
    PaymentFailedEvent event = EventJson.fromJson(jdbcTemplate.queryForObject(
        "SELECT payload FROM payment_outbox WHERE aggregate_uuid = ?", String.class,
        payment.getPaymentUuid().toString()), PaymentFailedEvent.class).payload();
    assertThat(event.orderUuid()).isEqualTo(payment.getOrderUuid().toString());
    assertThat(event.failCode()).isEqualTo("PAY_PROCESS_ABORTED");
    assertThat(event.failedAt()).isEqualTo(NOW.atZone(ZoneId.systemDefault()).toInstant());
  }

  @Test
  void READY가_아닌_결제는_바꾸지_않고_현재_상태를_돌려준다() {
    Payment processing = paymentRepository.findByPaymentUuid(payment.getPaymentUuid())
        .orElseThrow();
    processing.startApproval("tgen_" + UUID.randomUUID(), 58_000L, NOW);
    paymentRepository.save(processing);

    Payment result = fail("PAY_PROCESS_ABORTED", null);

    assertThat(result.getStatus()).isEqualTo(PaymentStatus.PROCESSING);
    assertThat(status()).isEqualTo("PROCESSING");
    assertThat(outboxCount()).isZero();
  }

  @Test
  void 이미_실패한_결제에_다시_와도_이벤트를_또_내지_않는다() {
    fail("PAY_PROCESS_ABORTED", null);

    Payment again = fail("REJECT_CARD_COMPANY", null);

    assertThat(again.getFailCode()).isEqualTo("PAY_PROCESS_ABORTED");
    assertThat(outboxCount()).isOne();
  }

  @Test
  void 다른_사람의_결제는_없는_결제로_숨기고_계정이_없으면_인증_오류다() {
    assertThatThrownBy(() -> failureService.fail(UUID.randomUUID(),
        payment.getPaymentUuid(), "PAY_PROCESS_ABORTED", null, NOW))
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.PAYMENT_NOT_FOUND);
    assertThatThrownBy(() -> failureService.fail(null, payment.getPaymentUuid(),
        "PAY_PROCESS_ABORTED", null, NOW))
        .extracting("errorCode")
        .isEqualTo(CommonErrorCode.UNAUTHORIZED);
    assertThat(status()).isEqualTo("READY");
  }

  private Payment fail(String code, String message) {
    return failureService.fail(ACCOUNT, payment.getPaymentUuid(), code, message, NOW);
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
