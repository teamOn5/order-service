package com.teamon5.livepick.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.EventJson;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import com.teamon5.livepick.payment.application.dto.PaymentApprovalStart;
import com.teamon5.livepick.payment.application.dto.PaymentApprovedEvent;
import com.teamon5.livepick.payment.application.dto.PaymentConfirmOutcome;
import com.teamon5.livepick.payment.application.dto.PaymentConfirmResult;
import com.teamon5.livepick.payment.application.dto.PaymentFailedEvent;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentOutboxEventRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentTransactionRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@Import({PaymentApprovalServiceImpl.class, PaymentRepositoryImpl.class,
    PaymentTransactionRepositoryImpl.class, PaymentEventPublishServiceImpl.class,
    PaymentOutboxEventRepositoryImpl.class})
class PaymentApprovalServiceIntegrationTest extends MySqlIntegrationTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final long AMOUNT = 58_000L;
  private static final LocalDateTime ORDERED_AT =
      LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
  private static final LocalDateTime NOW = ORDERED_AT.plusMinutes(5);
  private static final LocalDateTime APPROVED_AT = NOW.plusSeconds(3);

  @Autowired
  private PaymentApprovalService approvalService;

  @Autowired
  private PaymentRepository paymentRepository;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  private Payment payment;
  private String paymentKey;

  @BeforeEach
  void setUp() {
    payment = paymentRepository.save(
        Payment.create(UUID.randomUUID(), ACCOUNT, "울 니트 외 1건", AMOUNT, ORDERED_AT));
    paymentKey = "tgen_" + UUID.randomUUID();
  }

  @Test
  void 승인을_시작하면_결제는_처리_중이_되고_거래_UUID를_멱등키로_한_승인_거래가_생긴다() {
    PaymentApprovalStart start = start(NOW);

    assertThat(paymentRow()).containsEntry("status", "PROCESSING")
        .containsEntry("payment_key", paymentKey);
    assertThat(transactionRow(start.transaction().getTransactionUuid()))
        .containsEntry("transaction_type", "APPROVE")
        .containsEntry("status", "PROCESSING")
        .containsEntry("requested_amount", AMOUNT)
        .containsEntry("idempotency_key", start.transaction().getTransactionUuid().toString());
  }

  @Test
  void 금액이_다르면_결제를_바꾸지_않는다() {
    assertThatThrownBy(() -> approvalService.start(ACCOUNT, payment.getPaymentUuid(),
        paymentKey, AMOUNT - 1, NOW))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH);

    assertThat(paymentRow()).containsEntry("status", "READY");
    assertThat(transactionCount()).isZero();
  }

  @Test
  void 마감_시각_직전까지는_시작하고_마감_시각부터는_결제할_수_없는_상태로_막는다() {
    LocalDateTime expiresAt = payment.getExpiresAt();

    assertThatThrownBy(() -> start(expiresAt))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.INVALID_PAYMENT_STATUS);
    assertThat(start(expiresAt.minusNanos(1_000)).transaction()).isNotNull();
  }

  @Test
  void 다른_사람의_결제와_없는_결제는_같은_오류로_숨긴다() {
    assertThatThrownBy(() -> approvalService.start(UUID.randomUUID(), payment.getPaymentUuid(),
        paymentKey, AMOUNT, NOW))
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.PAYMENT_NOT_FOUND);
    assertThatThrownBy(() -> approvalService.start(ACCOUNT, UUID.randomUUID(), paymentKey,
        AMOUNT, NOW))
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.PAYMENT_NOT_FOUND);
  }

  @Test
  void 처리_중인_결제를_다시_시작하면_처리_중으로_알린다() {
    start(NOW);

    assertThatThrownBy(() -> start(NOW))
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.PAYMENT_IN_PROGRESS);
  }

  @Test
  void 승인되면_결제_정보와_PG_거래_키를_저장하고_PaymentApproved를_남긴다() {
    PaymentApprovalStart start = start(NOW);

    PaymentConfirmResult result = complete(start, PaymentGatewayResult.success(
        approved("DONE", AMOUNT, paymentKey)));

    assertThat(result.outcome()).isEqualTo(PaymentConfirmOutcome.APPROVED);
    assertThat(paymentRow()).containsEntry("status", "APPROVED")
        .containsEntry("method", "카드")
        .containsEntry("receipt_url", "https://receipt/1");
    assertThat(transactionRow(start.transaction().getTransactionUuid()))
        .containsEntry("status", "SUCCEEDED")
        .containsEntry("pg_transaction_key", "txkey1");
    PaymentApprovedEvent event = EventJson.fromJson(outboxPayload("PaymentApproved"),
        PaymentApprovedEvent.class).payload();
    assertThat(event.orderUuid()).isEqualTo(payment.getOrderUuid().toString());
    assertThat(event.approvedAmount()).isEqualTo(AMOUNT);
    assertThat(event.approvedAt())
        .isEqualTo(APPROVED_AT.atZone(ZoneId.systemDefault()).toInstant());
  }

  @Test
  void 거절되면_실패로_확정하고_PaymentFailed를_남긴다() {
    PaymentApprovalStart start = start(NOW);

    PaymentConfirmResult result = complete(start,
        PaymentGatewayResult.failed("REJECT_CARD_COMPANY", "결제 승인이 거절되었습니다."));

    assertThat(result.outcome()).isEqualTo(PaymentConfirmOutcome.REJECTED);
    assertThat(result.failCode()).isEqualTo("REJECT_CARD_COMPANY");
    assertThat(paymentRow()).containsEntry("status", "FAILED")
        .containsEntry("fail_code", "REJECT_CARD_COMPANY");
    assertThat(transactionRow(start.transaction().getTransactionUuid()))
        .containsEntry("status", "FAILED");
    PaymentFailedEvent event = EventJson.fromJson(outboxPayload("PaymentFailed"),
        PaymentFailedEvent.class).payload();
    assertThat(event.failCode()).isEqualTo("REJECT_CARD_COMPANY");
  }

  @Test
  void 결과를_모르면_결제는_처리_중으로_두고_거래만_UNKNOWN으로_남기며_이벤트가_없다() {
    PaymentApprovalStart start = start(NOW);

    PaymentConfirmResult result = complete(start,
        PaymentGatewayResult.unknown("PROVIDER_ERROR", "일시적인 오류"));

    assertThat(result.outcome()).isEqualTo(PaymentConfirmOutcome.PENDING);
    assertThat(paymentRow()).containsEntry("status", "PROCESSING");
    assertThat(transactionRow(start.transaction().getTransactionUuid()))
        .containsEntry("status", "UNKNOWN")
        .containsEntry("fail_message", "PROVIDER_ERROR: 일시적인 오류");
    assertThat(outboxCount()).isZero();
  }

  @Test
  void PG가_성공이라도_금액이나_상태가_맞지_않으면_승인으로_확정하지_않는다() {
    PaymentApprovalStart first = start(NOW);
    assertThat(complete(first, PaymentGatewayResult.success(
        approved("DONE", AMOUNT - 1, paymentKey))).outcome())
        .isEqualTo(PaymentConfirmOutcome.PENDING);

    setUp();
    PaymentApprovalStart second = start(NOW);
    assertThat(complete(second, PaymentGatewayResult.success(
        approved("WAITING_FOR_DEPOSIT", AMOUNT, paymentKey))).outcome())
        .isEqualTo(PaymentConfirmOutcome.PENDING);

    assertThat(paymentRow()).containsEntry("status", "PROCESSING");
    assertThat(outboxCount()).isZero();
  }

  @Test
  void 같은_paymentKey로_이미_승인된_결제는_거래를_새로_만들지_않는다() {
    complete(start(NOW), PaymentGatewayResult.success(approved("DONE", AMOUNT, paymentKey)));

    PaymentApprovalStart again = start(NOW);

    assertThat(again.isAlreadyApproved()).isTrue();
    assertThat(transactionCount()).isOne();
  }

  private PaymentApprovalStart start(LocalDateTime now) {
    return approvalService.start(ACCOUNT, payment.getPaymentUuid(), paymentKey, AMOUNT, now);
  }

  private PaymentConfirmResult complete(PaymentApprovalStart start,
      PaymentGatewayResult gatewayResult) {
    return approvalService.complete(payment.getPaymentUuid(),
        start.transaction().getTransactionUuid(), gatewayResult, NOW.plusSeconds(5));
  }

  private PaymentGatewayPayment approved(String status, long totalAmount, String key) {
    return new PaymentGatewayPayment(key, "txkey1", payment.getPaymentUuid().toString(),
        status, "카드", totalAmount, totalAmount, APPROVED_AT, "https://receipt/1", List.of());
  }

  private Map<String, Object> paymentRow() {
    return jdbcTemplate.queryForMap("SELECT * FROM payments WHERE payment_uuid = ?",
        payment.getPaymentUuid().toString());
  }

  private Map<String, Object> transactionRow(UUID transactionUuid) {
    return jdbcTemplate.queryForMap(
        "SELECT * FROM payment_transactions WHERE transaction_uuid = ?",
        transactionUuid.toString());
  }

  private long transactionCount() {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM payment_transactions t"
        + " JOIN payments p ON p.id = t.payment_id WHERE p.payment_uuid = ?", Long.class,
        payment.getPaymentUuid().toString());
  }

  private long outboxCount() {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM payment_outbox WHERE aggregate_uuid = ?", Long.class,
        payment.getPaymentUuid().toString());
  }

  private String outboxPayload(String eventType) {
    return jdbcTemplate.queryForObject("SELECT payload FROM payment_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = ?", String.class,
        payment.getPaymentUuid().toString(), eventType);
  }
}
