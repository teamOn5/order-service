package com.teamon5.livepick.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import com.teamon5.livepick.payment.application.dto.PaymentCancelCommand;
import com.teamon5.livepick.payment.application.dto.PaymentCancelFailedEvent;
import com.teamon5.livepick.payment.application.dto.PaymentCanceledEvent;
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
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Import({PaymentCancelServiceImpl.class, PaymentRepositoryImpl.class,
    PaymentTransactionRepositoryImpl.class, PaymentEventPublishServiceImpl.class,
    PaymentOutboxEventRepositoryImpl.class, PaymentPendingCancelRepositoryImpl.class})
class PaymentCancelServiceIntegrationTest extends MySqlIntegrationTest {

  private static final long AMOUNT = 58_000L;
  private static final LocalDateTime NOW = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
  private static final List<UUID> ITEMS = List.of(UUID.randomUUID(), UUID.randomUUID());

  @Autowired
  private PaymentCancelService cancelService;

  @Autowired
  private PaymentRepository paymentRepository;

  @Autowired
  private PaymentTransactionRepository transactionRepository;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @MockitoBean
  private PaymentGatewayClient paymentGatewayClient;

  @Test
  void READY_결제는_PG_호출_없이_CANCELED로_바꾸고_환불액_0으로_알린다() {
    Payment payment = readyPayment();
    PaymentCancelCommand command = command(payment, "FULL", 0L, "BUYER_REQUEST");

    cancelService.cancel(command, NOW);

    assertThat(status(payment)).isEqualTo("CANCELED");
    PaymentCanceledEvent event = canceledEvent(payment);
    assertThat(event.orderUuid()).isEqualTo(payment.getOrderUuid().toString());
    assertThat(event.cancelRequestUuid()).isEqualTo(command.cancelRequestUuid().toString());
    assertThat(event.cancelType()).isEqualTo("FULL");
    assertThat(event.orderItemUuids()).containsExactlyElementsOf(command.orderItemUuidStrings());
    assertThat(event.canceledAmount()).isZero();
    assertThat(event.reason()).isEqualTo("CANCEL_REQUESTED");
    assertThat(event.canceledAt()).isEqualTo(NOW.atZone(ZoneId.systemDefault()).toInstant());
    verify(paymentGatewayClient, never()).cancel(anyString(), anyLong(), anyString(), any());
  }

  @Test
  void 승인된_결제는_남은_금액을_취소_요청_키로_환불하고_CANCELED로_바꾼다() {
    Payment payment = approvedPayment();
    PaymentCancelCommand command = command(payment, "FULL", AMOUNT, "BUYER_REQUEST");
    given(paymentGatewayClient.cancel(payment.getPaymentKey(), AMOUNT, "구매자 취소 요청",
        command.cancelRequestUuid())).willReturn(canceled(payment, "CANCELED", 0L));

    cancelService.cancel(command, NOW);

    assertThat(jdbcTemplate.queryForMap(
        "SELECT status, canceled_amount FROM payments WHERE payment_uuid = ?",
        payment.getPaymentUuid().toString()))
        .containsEntry("status", "CANCELED")
        .containsEntry("canceled_amount", AMOUNT);
    assertThat(cancelTransaction(command))
        .containsEntry("status", "SUCCEEDED")
        .containsEntry("requested_amount", AMOUNT)
        .containsEntry("idempotency_key", command.cancelRequestUuid().toString())
        .containsEntry("pg_transaction_key", "cancel-txkey")
        .containsEntry("cancel_reason", "구매자 취소 요청");
    PaymentCanceledEvent event = canceledEvent(payment);
    assertThat(event.canceledAmount()).isEqualTo(AMOUNT);
    assertThat(event.cancelRequestUuid()).isEqualTo(command.cancelRequestUuid().toString());
    assertThat(event.orderItemUuids()).containsExactlyElementsOf(command.orderItemUuidStrings());
  }

  @Test
  void inventoryRejectionRefundsTheApprovedPayment() {
    Payment payment = approvedPayment();
    PaymentCancelCommand command = command(payment, "FULL", AMOUNT,
        "INVENTORY_RESERVATION_RELEASED");
    given(paymentGatewayClient.cancel(payment.getPaymentKey(), AMOUNT, "재고 예약 해제로 주문 취소",
        command.cancelRequestUuid())).willReturn(canceled(payment, "CANCELED", 0L));

    cancelService.cancel(command, NOW);

    assertThat(jdbcTemplate.queryForMap(
        "SELECT status, canceled_amount FROM payments WHERE payment_uuid = ?",
        payment.getPaymentUuid().toString()))
        .containsEntry("status", "CANCELED")
        .containsEntry("canceled_amount", AMOUNT);
    assertThat(cancelTransaction(command))
        .containsEntry("status", "SUCCEEDED")
        .containsEntry("requested_amount", AMOUNT)
        .containsEntry("idempotency_key", command.cancelRequestUuid().toString())
        .containsEntry("pg_transaction_key", "cancel-txkey")
        .containsEntry("cancel_reason", "재고 예약 해제로 주문 취소");
    PaymentCanceledEvent event = canceledEvent(payment);
    assertThat(event.canceledAmount()).isEqualTo(AMOUNT);
    assertThat(event.cancelRequestUuid()).isEqualTo(command.cancelRequestUuid().toString());
    assertThat(event.orderItemUuids()).containsExactlyElementsOf(command.orderItemUuidStrings());
  }

  @Test
  void 주문의_환불_요청_금액이_달라도_남은_결제_금액으로_환불한다() {
    Payment payment = approvedPayment();
    PaymentCancelCommand command = command(payment, "FULL", 1_000L, "SELLER_REQUEST");
    given(paymentGatewayClient.cancel(payment.getPaymentKey(), AMOUNT, "판매자 취소 요청",
        command.cancelRequestUuid())).willReturn(canceled(payment, "CANCELED", 0L));

    cancelService.cancel(command, NOW);

    assertThat(canceledEvent(payment).canceledAmount()).isEqualTo(AMOUNT);
  }

  @Test
  void 토스가_환불을_거절하면_결제는_그대로_두고_토스_코드로_취소_실패를_알린다() {
    Payment payment = approvedPayment();
    PaymentCancelCommand command = command(payment, "FULL", AMOUNT, "BUYER_REQUEST");
    given(paymentGatewayClient.cancel(anyString(), anyLong(), anyString(), any()))
        .willReturn(PaymentGatewayResult.failed("NOT_CANCELABLE_PAYMENT", "취소할 수 없는 결제입니다."));

    cancelService.cancel(command, NOW);

    assertThat(status(payment)).isEqualTo("APPROVED");
    assertThat(cancelTransaction(command))
        .containsEntry("status", "FAILED")
        .containsEntry("fail_code", "NOT_CANCELABLE_PAYMENT");
    PaymentCancelFailedEvent event = cancelFailedEvent(payment);
    assertThat(event.cancelRequestUuid()).isEqualTo(command.cancelRequestUuid().toString());
    assertThat(event.failCode()).isEqualTo("NOT_CANCELABLE_PAYMENT");
    assertThat(event.failMessage()).isEqualTo("취소할 수 없는 결제입니다.");
  }

  @Test
  void 환불_결과를_모르면_거래를_UNKNOWN으로_남기고_이벤트를_보내지_않는다() {
    Payment payment = approvedPayment();
    PaymentCancelCommand command = command(payment, "FULL", AMOUNT, "BUYER_REQUEST");
    given(paymentGatewayClient.cancel(anyString(), anyLong(), anyString(), any()))
        .willReturn(PaymentGatewayResult.unknown(null, "Read timed out"));

    cancelService.cancel(command, NOW);

    assertThat(status(payment)).isEqualTo("APPROVED");
    assertThat(cancelTransaction(command)).containsEntry("status", "UNKNOWN");
    assertThat(outboxCount(payment)).isZero();
  }

  @ParameterizedTest
  @CsvSource({"DONE, 0", "CANCELED, 1000"})
  void PG가_성공이라도_전액_취소_상태가_아니면_UNKNOWN으로_남긴다(String pgStatus, long balance) {
    Payment payment = approvedPayment();
    PaymentCancelCommand command = command(payment, "FULL", AMOUNT, "BUYER_REQUEST");
    given(paymentGatewayClient.cancel(anyString(), anyLong(), anyString(), any()))
        .willReturn(canceled(payment, pgStatus, balance));

    cancelService.cancel(command, NOW);

    assertThat(status(payment)).isEqualTo("APPROVED");
    assertThat(cancelTransaction(command)).containsEntry("status", "UNKNOWN");
    assertThat(outboxCount(payment)).isZero();
  }

  @Test
  void 이미_환불을_시작한_취소_요청이면_PG를_다시_부르지_않는다() {
    Payment payment = approvedPayment();
    PaymentCancelCommand command = command(payment, "FULL", AMOUNT, "BUYER_REQUEST");
    given(paymentGatewayClient.cancel(anyString(), anyLong(), anyString(), any()))
        .willReturn(PaymentGatewayResult.unknown(null, "Read timed out"));
    cancelService.cancel(command, NOW);

    cancelService.cancel(command, NOW);

    verify(paymentGatewayClient).cancel(anyString(), anyLong(), anyString(), any());
  }

  @Test
  void 부분_취소는_상태를_바꾸지_않고_지원하지_않는다고_알린다() {
    Payment payment = approvedPayment();

    cancelService.cancel(command(payment, "PARTIAL", 1_000L, "BUYER_REQUEST"), NOW);

    assertThat(status(payment)).isEqualTo("APPROVED");
    assertThat(cancelFailedEvent(payment).failCode()).isEqualTo("PARTIAL_CANCEL_NOT_SUPPORTED");
    verify(paymentGatewayClient, never()).cancel(anyString(), anyLong(), anyString(), any());
  }

  @Test
  void 이미_끝난_결제는_상태를_바꾸지_않고_이미_끝났다고_알린다() {
    Payment payment = readyPayment();
    payment.expire(payment.getExpiresAt());
    paymentRepository.save(payment);

    cancelService.cancel(command(payment, "FULL", 0L, "BUYER_REQUEST"), NOW);

    assertThat(status(payment)).isEqualTo("EXPIRED");
    assertThat(cancelFailedEvent(payment).failCode()).isEqualTo("PAYMENT_ALREADY_CLOSED");
  }

  @Test
  void 승인_중인_결제는_취소_요청을_한_번만_저장해_두고_상태와_이벤트는_그대로_둔다() {
    Payment payment = readyPayment();
    payment.startApproval("pk-" + UUID.randomUUID(), AMOUNT, NOW);
    paymentRepository.save(payment);
    PaymentCancelCommand command = command(payment, "FULL", AMOUNT, "SELLER_REQUEST");

    cancelService.cancel(command, NOW);
    cancelService.cancel(command, NOW);

    assertThat(status(payment)).isEqualTo("PROCESSING");
    assertThat(outboxCount(payment)).isZero();
    assertThat(jdbcTemplate.queryForMap("SELECT status, cancel_type, refund_amount, reason"
            + " FROM payment_pending_cancels WHERE cancel_request_uuid = ?",
        command.cancelRequestUuid().toString()))
        .containsEntry("status", "WAITING")
        .containsEntry("cancel_type", "FULL")
        .containsEntry("refund_amount", AMOUNT)
        .containsEntry("reason", "SELLER_REQUEST");
    verify(paymentGatewayClient, never()).cancel(anyString(), anyLong(), anyString(), any());
  }

  @Test
  void 결제가_아직_없으면_재시도하도록_예외를_던진다() {
    assertThatThrownBy(() -> cancelService.cancel(new PaymentCancelCommand(UUID.randomUUID(),
        UUID.randomUUID(), "FULL", ITEMS, 0L, "BUYER_REQUEST"), NOW))
        .isInstanceOf(IllegalStateException.class);
  }

  private Payment readyPayment() {
    return paymentRepository.save(Payment.create(UUID.randomUUID(), UUID.randomUUID(), "머그",
        AMOUNT, NOW.minusMinutes(1)));
  }

  private Payment approvedPayment() {
    Payment payment = readyPayment();
    payment.startApproval("pk-" + UUID.randomUUID(), AMOUNT, NOW);
    payment = paymentRepository.save(payment);
    PaymentTransaction approve = transactionRepository.save(
        PaymentTransaction.approve(payment.getId(), AMOUNT, LocalDateTime.now()));
    approve.succeed("approve-txkey", NOW);
    transactionRepository.save(approve);
    payment.approve("카드", "https://receipt", NOW);
    return paymentRepository.save(payment);
  }

  private static PaymentCancelCommand command(Payment payment, String cancelType,
      long refundAmount, String reason) {
    return new PaymentCancelCommand(payment.getOrderUuid(), UUID.randomUUID(), cancelType, ITEMS,
        refundAmount, reason);
  }

  private static PaymentGatewayResult canceled(Payment payment, String status, long balance) {
    return PaymentGatewayResult.success(new PaymentGatewayPayment(payment.getPaymentKey(),
        "cancel-txkey", payment.getPaymentUuid().toString(), status, "카드", AMOUNT, balance,
        NOW, "https://receipt", List.of()));
  }

  private String status(Payment payment) {
    return jdbcTemplate.queryForObject("SELECT status FROM payments WHERE payment_uuid = ?",
        String.class, payment.getPaymentUuid().toString());
  }

  private Map<String, Object> cancelTransaction(PaymentCancelCommand command) {
    return jdbcTemplate.queryForMap("SELECT * FROM payment_transactions"
        + " WHERE cancel_request_uuid = ?", command.cancelRequestUuid().toString());
  }

  private PaymentCanceledEvent canceledEvent(Payment payment) {
    return EventJson.fromJson(payload(payment, "PaymentCanceled"), PaymentCanceledEvent.class)
        .payload();
  }

  private PaymentCancelFailedEvent cancelFailedEvent(Payment payment) {
    return EventJson.fromJson(payload(payment, "PaymentCancelFailed"),
        PaymentCancelFailedEvent.class).payload();
  }

  private String payload(Payment payment, String eventType) {
    return jdbcTemplate.queryForObject("SELECT payload FROM payment_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = ?", String.class,
        payment.getPaymentUuid().toString(), eventType);
  }

  private long outboxCount(Payment payment) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM payment_outbox WHERE aggregate_uuid = ?", Long.class,
        payment.getPaymentUuid().toString());
  }
}
