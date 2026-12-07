package com.teamon5.livepick.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.msa.common.event.EventJson;
import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import com.teamon5.livepick.payment.application.dto.PaymentCanceledEvent;
import com.teamon5.livepick.payment.application.dto.PaymentFailedEvent;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import com.teamon5.livepick.payment.domain.repository.PaymentTransactionRepository;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentOutboxEventRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentPendingCancelRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentTransactionRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Import({PaymentReconciliationServiceImpl.class, PaymentApprovalServiceImpl.class,
    PaymentCancelServiceImpl.class, PaymentRepositoryImpl.class,
    PaymentTransactionRepositoryImpl.class, PaymentPendingCancelRepositoryImpl.class,
    PaymentEventPublishServiceImpl.class, PaymentOutboxEventRepositoryImpl.class})
class PaymentReconciliationServiceIntegrationTest extends MySqlIntegrationTest {

  private static final long AMOUNT = 58_000L;
  private static final LocalDateTime NOW = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
  private static final List<UUID> ITEMS = List.of(UUID.randomUUID());

  @Autowired
  private PaymentReconciliationService reconciliationService;

  @Autowired
  private PaymentRepository paymentRepository;

  @Autowired
  private PaymentTransactionRepository transactionRepository;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @MockitoBean
  private PaymentGatewayClient paymentGatewayClient;

  @Test
  void 토스에서_승인된_결제면_승인으로_확정하고_PaymentApproved를_남긴다() {
    Payment payment = processingPayment();
    PaymentTransaction approve = unknownApproval(payment);
    givenLookup(payment, "DONE", AMOUNT);

    reconciliationService.reconcile(approve.getTransactionUuid(), NOW);

    assertThat(status(payment)).isEqualTo("APPROVED");
    assertThat(transaction(approve))
        .containsEntry("status", "SUCCEEDED")
        .containsEntry("reconcile_count", 1);
    assertThat(eventCount(payment, "PaymentApproved")).isOne();
    verify(paymentGatewayClient, never()).confirm(anyString(), any(), anyLong(), any());
  }

  @Test
  void 결과_저장에_실패해_처리_중으로_남은_승인_거래도_확정한다() {
    Payment payment = processingPayment();
    PaymentTransaction approve = transactionRepository.save(
        PaymentTransaction.approve(payment.getId(), AMOUNT, NOW.minusMinutes(10)));
    givenLookup(payment, "DONE", AMOUNT);

    reconciliationService.reconcile(approve.getTransactionUuid(), NOW);

    assertThat(status(payment)).isEqualTo("APPROVED");
    assertThat(transaction(approve)).containsEntry("status", "SUCCEEDED");
  }

  @Test
  void 토스에서_승인되지_않고_끝난_결제면_실패로_확정하고_PaymentFailed를_남긴다() {
    Payment payment = processingPayment();
    PaymentTransaction approve = unknownApproval(payment);
    givenLookup(payment, "ABORTED", AMOUNT);

    reconciliationService.reconcile(approve.getTransactionUuid(), NOW);

    assertThat(status(payment)).isEqualTo("FAILED");
    assertThat(transaction(approve)).containsEntry("status", "FAILED");
    PaymentFailedEvent event = EventJson.fromJson(payload(payment, "PaymentFailed"),
        PaymentFailedEvent.class).payload();
    assertThat(event.failCode()).isEqualTo("ABORTED");
  }

  @Test
  void 승인_요청이_토스에_반영되지_않았으면_같은_멱등_키로_다시_승인을_요청한다() {
    Payment payment = processingPayment();
    PaymentTransaction approve = unknownApproval(payment);
    givenLookup(payment, "IN_PROGRESS", AMOUNT);
    given(paymentGatewayClient.confirm(payment.getPaymentKey(), payment.getPaymentUuid(),
        AMOUNT, approve.getTransactionUuid()))
        .willReturn(PaymentGatewayResult.success(pgPayment(payment, "DONE", AMOUNT)));

    reconciliationService.reconcile(approve.getTransactionUuid(), NOW);

    assertThat(status(payment)).isEqualTo("APPROVED");
    assertThat(eventCount(payment, "PaymentApproved")).isOne();
  }

  @Test
  void 다시_요청한_승인이_거절되면_실패로_확정한다() {
    Payment payment = processingPayment();
    PaymentTransaction approve = unknownApproval(payment);
    givenLookup(payment, "IN_PROGRESS", AMOUNT);
    given(paymentGatewayClient.confirm(anyString(), any(), anyLong(), any()))
        .willReturn(PaymentGatewayResult.failed("REJECT_CARD_PAYMENT", "한도 초과"));

    reconciliationService.reconcile(approve.getTransactionUuid(), NOW);

    assertThat(status(payment)).isEqualTo("FAILED");
    assertThat(eventCount(payment, "PaymentFailed")).isOne();
  }

  @Test
  void 조회가_실패하면_UNKNOWN으로_두고_다음_확인을_1분_뒤로_미룬다() {
    Payment payment = processingPayment();
    PaymentTransaction approve = unknownApproval(payment);
    given(paymentGatewayClient.getPayment(payment.getPaymentKey()))
        .willReturn(PaymentGatewayResult.unknown(null, "Read timed out"));

    reconciliationService.reconcile(approve.getTransactionUuid(), NOW);

    assertThat(status(payment)).isEqualTo("PROCESSING");
    assertThat(transaction(approve))
        .containsEntry("status", "UNKNOWN")
        .containsEntry("reconcile_count", 1)
        .containsEntry("fail_message", "Read timed out");
    assertThat(jdbcTemplate.queryForObject("SELECT next_reconcile_at FROM payment_transactions"
            + " WHERE transaction_uuid = ?", LocalDateTime.class,
        approve.getTransactionUuid().toString())).isEqualTo(NOW.plusMinutes(1));
    assertThat(outboxCount(payment)).isZero();
  }

  @Test
  void 마지막_확인에서도_모르면_더는_보정_대상으로_고르지_않는다() {
    Payment payment = processingPayment();
    PaymentTransaction approve = unknownApproval(payment);
    for (int i = 0; i < PaymentTransaction.MAX_RECONCILE_COUNT - 1; i++) {
      approve.recordReconcileAttempt(NOW.minusDays(1));
    }
    transactionRepository.save(approve);
    given(paymentGatewayClient.getPayment(anyString()))
        .willReturn(PaymentGatewayResult.unknown("PROVIDER_ERROR", null));

    reconciliationService.reconcile(approve.getTransactionUuid(), NOW);

    assertThat(transaction(approve))
        .containsEntry("status", "UNKNOWN")
        .containsEntry("reconcile_count", 10);
    assertThat(transactionRepository.findReconcileTargetUuids(NOW.plusDays(1),
        Integer.MAX_VALUE)).doesNotContain(approve.getTransactionUuid());
  }

  @Test
  void 토스에서_전액_취소된_결제면_환불로_확정하고_PaymentCanceled를_남긴다() {
    Payment payment = approvedPayment();
    PaymentTransaction cancel = unknownRefund(payment);
    givenLookup(payment, "CANCELED", 0L);

    reconciliationService.reconcile(cancel.getTransactionUuid(), NOW);

    assertThat(status(payment)).isEqualTo("CANCELED");
    assertThat(transaction(cancel)).containsEntry("status", "SUCCEEDED");
    PaymentCanceledEvent event = EventJson.fromJson(payload(payment, "PaymentCanceled"),
        PaymentCanceledEvent.class).payload();
    assertThat(event.cancelRequestUuid()).isEqualTo(cancel.getCancelRequestUuid().toString());
    assertThat(event.orderItemUuids()).containsExactly(ITEMS.get(0).toString());
    assertThat(event.canceledAmount()).isEqualTo(AMOUNT);
    verify(paymentGatewayClient, never()).cancel(anyString(), anyLong(), anyString(), any());
  }

  @Test
  void 환불_요청이_토스에_반영되지_않았으면_취소_요청_키로_다시_환불을_요청한다() {
    Payment payment = approvedPayment();
    PaymentTransaction cancel = unknownRefund(payment);
    givenLookup(payment, "DONE", AMOUNT);
    given(paymentGatewayClient.cancel(payment.getPaymentKey(), AMOUNT, "구매자 취소 요청",
        cancel.getCancelRequestUuid()))
        .willReturn(PaymentGatewayResult.success(pgPayment(payment, "CANCELED", 0L)));

    reconciliationService.reconcile(cancel.getTransactionUuid(), NOW);

    assertThat(status(payment)).isEqualTo("CANCELED");
    assertThat(eventCount(payment, "PaymentCanceled")).isOne();
  }

  @Test
  void 다시_요청한_환불이_거절되면_PaymentCancelFailed를_남긴다() {
    Payment payment = approvedPayment();
    PaymentTransaction cancel = unknownRefund(payment);
    givenLookup(payment, "DONE", AMOUNT);
    given(paymentGatewayClient.cancel(anyString(), anyLong(), anyString(), any()))
        .willReturn(PaymentGatewayResult.failed("NOT_CANCELABLE_PAYMENT", "취소 불가"));

    reconciliationService.reconcile(cancel.getTransactionUuid(), NOW);

    assertThat(status(payment)).isEqualTo("APPROVED");
    assertThat(transaction(cancel)).containsEntry("status", "FAILED");
    assertThat(eventCount(payment, "PaymentCancelFailed")).isOne();
  }

  @Test
  void 이미_확정된_거래나_결제_상태가_맞지_않는_거래는_토스를_조회하지_않는다() {
    Payment payment = processingPayment();
    PaymentTransaction approve = unknownApproval(payment);
    approve.succeed("txkey", NOW);
    transactionRepository.save(approve);
    Payment failed = processingPayment();
    PaymentTransaction orphan = unknownApproval(failed);
    Payment current = paymentRepository.findById(failed.getId()).orElseThrow();
    current.fail("REJECT_CARD_PAYMENT", null);
    paymentRepository.save(current);

    reconciliationService.reconcile(approve.getTransactionUuid(), NOW);
    reconciliationService.reconcile(orphan.getTransactionUuid(), NOW);

    verify(paymentGatewayClient, never()).getPayment(anyString());
    assertThat(transaction(orphan)).containsEntry("reconcile_count", 1);
  }

  private Payment processingPayment() {
    Payment payment = Payment.create(UUID.randomUUID(), UUID.randomUUID(), "머그", AMOUNT,
        NOW.minusMinutes(20));
    payment.startApproval("pk-" + UUID.randomUUID(), AMOUNT, NOW.minusMinutes(10));
    return paymentRepository.save(payment);
  }

  private PaymentTransaction unknownApproval(Payment payment) {
    PaymentTransaction approve = PaymentTransaction.approve(payment.getId(), AMOUNT,
        NOW.minusMinutes(10));
    approve.markUnknown(null, "timeout");
    return transactionRepository.save(approve);
  }

  private Payment approvedPayment() {
    Payment payment = processingPayment();
    PaymentTransaction approve = transactionRepository.save(
        PaymentTransaction.approve(payment.getId(), AMOUNT, NOW.minusMinutes(10)));
    approve.succeed("approve-txkey", NOW);
    transactionRepository.save(approve);
    payment.approve("카드", "https://receipt", NOW);
    return paymentRepository.save(payment);
  }

  private PaymentTransaction unknownRefund(Payment payment) {
    PaymentTransaction approve = transactionRepository.findSucceededApproval(payment.getId())
        .orElseThrow();
    PaymentTransaction cancel = PaymentTransaction.cancel(payment.getId(), approve.getId(),
        AMOUNT, UUID.randomUUID(), ITEMS, "구매자 취소 요청");
    cancel.markUnknown(null, "timeout");
    return transactionRepository.save(cancel);
  }

  private void givenLookup(Payment payment, String pgStatus, long balance) {
    given(paymentGatewayClient.getPayment(payment.getPaymentKey()))
        .willReturn(PaymentGatewayResult.success(pgPayment(payment, pgStatus, balance)));
  }

  private static PaymentGatewayPayment pgPayment(Payment payment, String pgStatus,
      long balance) {
    return new PaymentGatewayPayment(payment.getPaymentKey(), "txkey-" + pgStatus,
        payment.getPaymentUuid().toString(), pgStatus, "카드", AMOUNT, balance, NOW,
        "https://receipt", List.of());
  }

  private String status(Payment payment) {
    return jdbcTemplate.queryForObject("SELECT status FROM payments WHERE payment_uuid = ?",
        String.class, payment.getPaymentUuid().toString());
  }

  private Map<String, Object> transaction(PaymentTransaction transaction) {
    return jdbcTemplate.queryForMap("SELECT * FROM payment_transactions"
        + " WHERE transaction_uuid = ?", transaction.getTransactionUuid().toString());
  }

  private String payload(Payment payment, String eventType) {
    return jdbcTemplate.queryForObject("SELECT payload FROM payment_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = ?", String.class,
        payment.getPaymentUuid().toString(), eventType);
  }

  private long eventCount(Payment payment, String eventType) {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM payment_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = ?", Long.class,
        payment.getPaymentUuid().toString(), eventType);
  }

  private long outboxCount(Payment payment) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM payment_outbox WHERE aggregate_uuid = ?", Long.class,
        payment.getPaymentUuid().toString());
  }
}
