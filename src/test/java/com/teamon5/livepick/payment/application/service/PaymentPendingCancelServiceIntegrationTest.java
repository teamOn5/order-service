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
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.model.PaymentPendingCancel;
import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import com.teamon5.livepick.payment.domain.repository.PaymentPendingCancelRepository;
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
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Import({PaymentPendingCancelServiceImpl.class, PaymentCancelServiceImpl.class,
    PaymentRepositoryImpl.class, PaymentTransactionRepositoryImpl.class,
    PaymentPendingCancelRepositoryImpl.class, PaymentEventPublishServiceImpl.class,
    PaymentOutboxEventRepositoryImpl.class})
class PaymentPendingCancelServiceIntegrationTest extends MySqlIntegrationTest {

  private static final long AMOUNT = 58_000L;
  private static final LocalDateTime NOW = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
  private static final List<UUID> ITEMS = List.of(UUID.randomUUID());

  @Autowired
  private PaymentPendingCancelService pendingCancelService;

  @Autowired
  private PaymentRepository paymentRepository;

  @Autowired
  private PaymentTransactionRepository transactionRepository;

  @Autowired
  private PaymentPendingCancelRepository pendingCancelRepository;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @MockitoBean
  private PaymentGatewayClient paymentGatewayClient;

  @Test
  void 승인된_결제면_받아_둔_취소_요청으로_환불하고_대기_요청을_끝낸다() {
    Payment payment = processingPayment();
    PaymentPendingCancel pendingCancel = pendingCancel(payment);
    approve(payment);
    given(paymentGatewayClient.cancel(payment.getPaymentKey(), AMOUNT, "구매자 취소 요청",
        pendingCancel.getCancelRequestUuid()))
        .willReturn(PaymentGatewayResult.success(new PaymentGatewayPayment(
            payment.getPaymentKey(), "cancel-txkey", payment.getPaymentUuid().toString(),
            "CANCELED", "카드", AMOUNT, 0L, NOW, "https://receipt", List.of())));

    assertThat(pendingCancelService.process(pendingCancel.getId(), NOW)).isTrue();

    assertThat(status(payment)).isEqualTo("CANCELED");
    assertThat(pendingStatus(pendingCancel)).isEqualTo("DONE");
    PaymentCanceledEvent event = EventJson.fromJson(jdbcTemplate.queryForObject(
        "SELECT payload FROM payment_outbox WHERE aggregate_uuid = ?"
            + " AND event_type = 'PaymentCanceled'", String.class,
        payment.getPaymentUuid().toString()), PaymentCanceledEvent.class).payload();
    assertThat(event.cancelRequestUuid())
        .isEqualTo(pendingCancel.getCancelRequestUuid().toString());
    assertThat(event.orderItemUuids()).containsExactly(ITEMS.get(0).toString());
    assertThat(event.canceledAmount()).isEqualTo(AMOUNT);
    assertThat(event.reason()).isEqualTo("CANCEL_REQUESTED");
  }

  @Test
  void 승인이_실패한_결제면_환불도_이벤트도_없이_대기_요청을_끝낸다() {
    Payment payment = processingPayment();
    PaymentPendingCancel pendingCancel = pendingCancel(payment);
    payment.fail("REJECT_CARD_PAYMENT", "한도 초과");
    paymentRepository.save(payment);

    assertThat(pendingCancelService.process(pendingCancel.getId(), NOW)).isTrue();

    assertThat(pendingStatus(pendingCancel)).isEqualTo("DONE");
    assertThat(outboxCount(payment)).isZero();
    verify(paymentGatewayClient, never()).cancel(anyString(), anyLong(), anyString(), any());
  }

  @Test
  void 아직_승인_중이면_대기_요청을_그대로_둔다() {
    Payment payment = processingPayment();
    PaymentPendingCancel pendingCancel = pendingCancel(payment);

    assertThat(pendingCancelService.process(pendingCancel.getId(), NOW)).isFalse();

    assertThat(pendingStatus(pendingCancel)).isEqualTo("WAITING");
    verify(paymentGatewayClient, never()).cancel(anyString(), anyLong(), anyString(), any());
  }

  @Test
  void 환불_결과를_모르면_거래를_보정에_맡기고_대기_요청은_끝낸다() {
    Payment payment = processingPayment();
    PaymentPendingCancel pendingCancel = pendingCancel(payment);
    approve(payment);
    given(paymentGatewayClient.cancel(anyString(), anyLong(), anyString(), any()))
        .willReturn(PaymentGatewayResult.unknown(null, "Read timed out"));

    assertThat(pendingCancelService.process(pendingCancel.getId(), NOW)).isTrue();

    assertThat(status(payment)).isEqualTo("APPROVED");
    assertThat(pendingStatus(pendingCancel)).isEqualTo("DONE");
    assertThat(jdbcTemplate.queryForObject("SELECT status FROM payment_transactions"
            + " WHERE cancel_request_uuid = ?", String.class,
        pendingCancel.getCancelRequestUuid().toString())).isEqualTo("UNKNOWN");
  }

  @Test
  void 이미_끝낸_대기_요청이나_없는_요청은_다시_처리하지_않는다() {
    Payment payment = processingPayment();
    PaymentPendingCancel pendingCancel = pendingCancel(payment);
    payment.fail("REJECT_CARD_PAYMENT", null);
    paymentRepository.save(payment);
    pendingCancelService.process(pendingCancel.getId(), NOW);

    assertThat(pendingCancelService.process(pendingCancel.getId(), NOW)).isFalse();
    assertThat(pendingCancelService.process(Long.MAX_VALUE, NOW)).isFalse();
  }

  private Payment processingPayment() {
    Payment payment = Payment.create(UUID.randomUUID(), UUID.randomUUID(), "머그", AMOUNT,
        NOW.minusMinutes(1));
    payment.startApproval("pk-" + UUID.randomUUID(), AMOUNT, NOW);
    return paymentRepository.save(payment);
  }

  private void approve(Payment payment) {
    PaymentTransaction approve = transactionRepository.save(
        PaymentTransaction.approve(payment.getId(), AMOUNT, LocalDateTime.now()));
    approve.succeed("approve-txkey", NOW);
    transactionRepository.save(approve);
    Payment current = paymentRepository.findById(payment.getId()).orElseThrow();
    current.approve("카드", "https://receipt", NOW);
    paymentRepository.save(current);
  }

  private PaymentPendingCancel pendingCancel(Payment payment) {
    return pendingCancelRepository.save(PaymentPendingCancel.create(payment.getId(),
        UUID.randomUUID(), "FULL", ITEMS, AMOUNT, "BUYER_REQUEST"));
  }

  private String status(Payment payment) {
    return jdbcTemplate.queryForObject("SELECT status FROM payments WHERE payment_uuid = ?",
        String.class, payment.getPaymentUuid().toString());
  }

  private String pendingStatus(PaymentPendingCancel pendingCancel) {
    return jdbcTemplate.queryForObject("SELECT status FROM payment_pending_cancels WHERE id = ?",
        String.class, pendingCancel.getId());
  }

  private long outboxCount(Payment payment) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM payment_outbox WHERE aggregate_uuid = ?", Long.class,
        payment.getPaymentUuid().toString());
  }
}
