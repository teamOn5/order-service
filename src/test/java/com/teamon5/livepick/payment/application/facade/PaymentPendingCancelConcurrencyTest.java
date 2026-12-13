package com.teamon5.livepick.payment.application.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventJson;
import com.msa.common.event.order.OrderCancelRequestedEvent;
import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import com.teamon5.livepick.payment.application.service.OrderEventService;
import com.teamon5.livepick.payment.application.service.OrderEventServiceImpl;
import com.teamon5.livepick.payment.application.service.PaymentApprovalServiceImpl;
import com.teamon5.livepick.payment.application.service.PaymentCancelServiceImpl;
import com.teamon5.livepick.payment.application.service.PaymentEventPublishServiceImpl;
import com.teamon5.livepick.payment.application.service.PaymentPendingCancelServiceImpl;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import com.teamon5.livepick.payment.domain.repository.PaymentTransactionRepository;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentOutboxEventRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentPendingCancelRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentProcessedEventRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentTransactionRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Import({PaymentPendingCancelFacade.class, PaymentPendingCancelServiceImpl.class,
    PaymentConfirmFacade.class, PaymentApprovalServiceImpl.class, OrderEventServiceImpl.class,
    PaymentCancelServiceImpl.class, PaymentProcessedEventRepositoryImpl.class,
    PaymentRepositoryImpl.class, PaymentTransactionRepositoryImpl.class,
    PaymentPendingCancelRepositoryImpl.class, PaymentEventPublishServiceImpl.class,
    PaymentOutboxEventRepositoryImpl.class})
class PaymentPendingCancelConcurrencyTest extends MySqlIntegrationTest {

  private static final int INSTANCE_COUNT = 10;
  private static final long AMOUNT = 58_000L;

  @Autowired
  private PaymentPendingCancelFacade pendingCancelFacade;

  @Autowired
  private PaymentConfirmFacade confirmFacade;

  @Autowired
  private OrderEventService orderEventService;

  @Autowired
  private PaymentRepository paymentRepository;

  @Autowired
  private PaymentTransactionRepository transactionRepository;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @MockitoBean
  private PaymentGatewayClient paymentGatewayClient;

  @RepeatedTest(5)
  void 결제_승인과_취소_요청이_겹쳐도_결제는_취소로_끝나고_환불은_많아야_한_번이다() throws Exception {
    Payment payment = paymentRepository.save(Payment.create(UUID.randomUUID(),
        UUID.randomUUID(), "머그", AMOUNT, LocalDateTime.now().minusMinutes(1)));
    String paymentKey = "tgen_" + UUID.randomUUID();
    given(paymentGatewayClient.confirm(anyString(), any(), anyLong(), any()))
        .willReturn(PaymentGatewayResult.success(pgPayment(payment, paymentKey, "DONE", AMOUNT)));
    givenRefundSucceeds(payment, paymentKey);
    String message = cancelMessage(payment);

    List<Throwable> results = ConcurrentRunner.run(List.<Callable<Object>>of(
        () -> confirmFacade.confirm(payment.getAccountUuid(), payment.getPaymentUuid(),
            paymentKey, AMOUNT),
        () -> {
          deliverWithRetry(message);
          return null;
        }));
    pendingCancelFacade.processDue(LocalDateTime.now(), Integer.MAX_VALUE);

    assertThat(results.get(1)).isNull();
    assertThat(status(payment)).isEqualTo("CANCELED");
    assertThat(eventCount(payment, "PaymentCanceled")).isOne();
    if (eventCount(payment, "PaymentApproved") == 1) {
      assertThat(results.get(0)).isNull();
      verify(paymentGatewayClient).cancel(anyString(), anyLong(), anyString(), any());
      assertThat(canceledAmount(payment)).isEqualTo(AMOUNT);
    } else {
      // 취소가 먼저 반영되면 승인을 시작하지 못하고 결제 전 취소로 끝난다.
      assertThat(results.get(0)).isInstanceOf(BusinessException.class);
      verify(paymentGatewayClient, never()).cancel(anyString(), anyLong(), anyString(), any());
      assertThat(canceledAmount(payment)).isZero();
    }
  }

  @Test
  void 여러_인스턴스가_같은_대기_요청을_동시에_처리해도_환불은_한_번이다() throws Exception {
    Payment payment = Payment.create(UUID.randomUUID(), UUID.randomUUID(), "머그", AMOUNT,
        LocalDateTime.now().minusMinutes(1));
    String paymentKey = "pk-" + UUID.randomUUID();
    payment.startApproval(paymentKey, AMOUNT, LocalDateTime.now());
    Payment processing = paymentRepository.save(payment);
    orderEventService.handle(cancelMessage(processing));
    approve(processing);
    givenRefundSucceeds(processing, paymentKey);
    List<Callable<Object>> instances = new ArrayList<>();
    for (int i = 0; i < INSTANCE_COUNT; i++) {
      instances.add(() -> pendingCancelFacade.processDue(LocalDateTime.now(),
          Integer.MAX_VALUE));
    }

    assertThat(ConcurrentRunner.run(instances)).containsOnlyNulls();

    verify(paymentGatewayClient).cancel(anyString(), anyLong(), anyString(), any());
    assertThat(status(processing)).isEqualTo("CANCELED");
    assertThat(eventCount(processing, "PaymentCanceled")).isOne();
    assertThat(jdbcTemplate.queryForObject("SELECT status FROM payment_pending_cancels"
        + " WHERE payment_id = ?", String.class, processing.getId())).isEqualTo("DONE");
  }

  // Kafka는 충돌로 실패한 메시지를 다시 전달한다.
  private void deliverWithRetry(String message) {
    try {
      orderEventService.handle(message);
    } catch (ConcurrencyFailureException e) {
      orderEventService.handle(message);
    }
  }

  // 응답을 늦춰 다른 인스턴스의 처리와 겹치게 한다.
  private void givenRefundSucceeds(Payment payment, String paymentKey) {
    given(paymentGatewayClient.cancel(anyString(), anyLong(), anyString(), any()))
        .willAnswer(invocation -> {
          Thread.sleep(100);
          return PaymentGatewayResult.success(pgPayment(payment, paymentKey, "CANCELED", 0L));
        });
  }

  private void approve(Payment payment) {
    LocalDateTime now = LocalDateTime.now();
    PaymentTransaction approve = transactionRepository.save(
        PaymentTransaction.approve(payment.getId(), AMOUNT, LocalDateTime.now()));
    approve.succeed("approve-txkey", now);
    transactionRepository.save(approve);
    payment.approve("카드", "https://receipt", now);
    paymentRepository.save(payment);
  }

  private static PaymentGatewayPayment pgPayment(Payment payment, String paymentKey,
      String status, long balance) {
    return new PaymentGatewayPayment(paymentKey, "txkey-" + status,
        payment.getPaymentUuid().toString(), status, "카드", AMOUNT, balance,
        LocalDateTime.now(), "https://receipt", List.of());
  }

  private static String cancelMessage(Payment payment) {
    return EventJson.toJson(EventEnvelope.of(new OrderCancelRequestedEvent(
        payment.getOrderUuid().toString(), UUID.randomUUID().toString(),
        payment.getAccountUuid().toString(), "FULL", List.of(), AMOUNT, "BUYER",
        "BUYER_REQUEST", null, Instant.now())));
  }

  private String status(Payment payment) {
    return jdbcTemplate.queryForObject("SELECT status FROM payments WHERE payment_uuid = ?",
        String.class, payment.getPaymentUuid().toString());
  }

  private long canceledAmount(Payment payment) {
    return jdbcTemplate.queryForObject(
        "SELECT canceled_amount FROM payments WHERE payment_uuid = ?", Long.class,
        payment.getPaymentUuid().toString());
  }

  private long eventCount(Payment payment, String eventType) {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM payment_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = ?", Long.class,
        payment.getPaymentUuid().toString(), eventType);
  }
}
