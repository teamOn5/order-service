package com.teamon5.livepick.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventJson;
import com.msa.common.event.order.OrderCancelRequestedEvent;
import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Import({OrderEventServiceImpl.class, PaymentCancelServiceImpl.class,
    PaymentExpirationServiceImpl.class, PaymentProcessedEventRepositoryImpl.class,
    PaymentRepositoryImpl.class, PaymentTransactionRepositoryImpl.class,
    PaymentEventPublishServiceImpl.class, PaymentOutboxEventRepositoryImpl.class,
    PaymentPendingCancelRepositoryImpl.class})
class PaymentCancelConcurrencyTest extends MySqlIntegrationTest {

  private static final int DELIVERY_COUNT = 10;
  private static final long AMOUNT = 58_000L;

  @Autowired
  private OrderEventService orderEventService;

  @Autowired
  private PaymentExpirationService expirationService;

  @Autowired
  private PaymentRepository paymentRepository;

  @Autowired
  private PaymentTransactionRepository transactionRepository;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @MockitoBean
  private PaymentGatewayClient paymentGatewayClient;

  @Test
  void 같은_취소_요청을_동시에_여러_번_받아도_환불은_한_번이다() throws Exception {
    Payment payment = approvedPayment();
    givenRefundSucceeds(payment);
    String message = cancelMessage(payment, UUID.randomUUID());

    List<Throwable> results = ConcurrentRunner.run(deliveries(message));

    assertThat(results).containsOnlyNulls();
    verify(paymentGatewayClient).cancel(anyString(), anyLong(), anyString(), any());
    assertThat(status(payment)).isEqualTo("CANCELED");
    assertThat(eventCount(payment, "PaymentCanceled")).isOne();
  }

  @RepeatedTest(5)
  void 같은_취소_요청이_다른_eventId로_동시에_와도_환불_거래는_하나다() throws Exception {
    Payment payment = approvedPayment();
    givenRefundSucceeds(payment);
    UUID cancelRequest = UUID.randomUUID();
    List<Callable<Object>> deliveries = new ArrayList<>();
    for (int i = 0; i < DELIVERY_COUNT; i++) {
      String message = cancelMessage(payment, cancelRequest);
      deliveries.add(() -> {
        orderEventService.handle(message);
        return null;
      });
    }

    List<Throwable> results = ConcurrentRunner.run(deliveries);

    // 늦게 온 쪽은 유니크 위반·교착·버전 충돌로 롤백되고 Kafka가 다시 처리한다.
    assertThat(results).allSatisfy(result -> assertThat(result).satisfiesAnyOf(
        r -> assertThat(r).isNull(),
        r -> assertThat(r).isInstanceOf(DataIntegrityViolationException.class),
        r -> assertThat(r).isInstanceOf(ConcurrencyFailureException.class)));
    verify(paymentGatewayClient).cancel(anyString(), anyLong(), anyString(), any());
    assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM payment_transactions"
        + " WHERE cancel_request_uuid = ?", Long.class, cancelRequest.toString())).isOne();
    assertThat(eventCount(payment, "PaymentCanceled")).isOne();
  }

  @RepeatedTest(5)
  void 취소와_만료가_겹치면_한쪽만_반영된다() throws Exception {
    Payment payment = paymentRepository.save(Payment.create(UUID.randomUUID(),
        UUID.randomUUID(), "머그", AMOUNT, LocalDateTime.now().minusMinutes(1)));
    String message = cancelMessage(payment, UUID.randomUUID());

    List<Throwable> results = ConcurrentRunner.run(List.<Callable<Object>>of(
        () -> {
          orderEventService.handle(message);
          return null;
        },
        () -> expirationService.expire(payment.getPaymentUuid(), payment.getExpiresAt())));

    assertThat(results).allSatisfy(result -> assertThat(result).satisfiesAnyOf(
        r -> assertThat(r).isNull(),
        r -> assertThat(r).isInstanceOf(OptimisticLockingFailureException.class)));
    String status = status(payment);
    assertThat(status).isIn("CANCELED", "EXPIRED");
    assertThat(eventCount(payment, "PaymentCanceled")).isOne();
    assertThat(jdbcTemplate.queryForObject("SELECT payload FROM payment_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = 'PaymentCanceled'", String.class,
        payment.getPaymentUuid().toString()))
        .contains(status.equals("CANCELED") ? "CANCEL_REQUESTED" : "\"EXPIRED\"");
  }

  private List<Callable<Object>> deliveries(String message) {
    List<Callable<Object>> deliveries = new ArrayList<>();
    for (int i = 0; i < DELIVERY_COUNT; i++) {
      deliveries.add(() -> {
        orderEventService.handle(message);
        return null;
      });
    }
    return deliveries;
  }

  // 응답을 늦춰 다른 수신이 처리 중인 트랜잭션과 겹치게 한다.
  private void givenRefundSucceeds(Payment payment) {
    given(paymentGatewayClient.cancel(anyString(), anyLong(), anyString(), any()))
        .willAnswer(invocation -> {
          Thread.sleep(100);
          return PaymentGatewayResult.success(new PaymentGatewayPayment(
              payment.getPaymentKey(), "cancel-txkey", payment.getPaymentUuid().toString(),
              "CANCELED", "카드", AMOUNT, 0L, LocalDateTime.now(), "https://receipt",
              List.of()));
        });
  }

  private Payment approvedPayment() {
    LocalDateTime now = LocalDateTime.now();
    Payment payment = paymentRepository.save(Payment.create(UUID.randomUUID(),
        UUID.randomUUID(), "머그", AMOUNT, now.minusMinutes(1)));
    payment.startApproval("pk-" + UUID.randomUUID(), AMOUNT, now);
    payment = paymentRepository.save(payment);
    PaymentTransaction approve = transactionRepository.save(
        PaymentTransaction.approve(payment.getId(), AMOUNT, LocalDateTime.now()));
    approve.succeed("approve-txkey", now);
    transactionRepository.save(approve);
    payment.approve("카드", "https://receipt", now);
    return paymentRepository.save(payment);
  }

  // 호출할 때마다 eventId가 새로 생긴다.
  private static String cancelMessage(Payment payment, UUID cancelRequest) {
    return EventJson.toJson(EventEnvelope.of(new OrderCancelRequestedEvent(
        payment.getOrderUuid().toString(), cancelRequest.toString(),
        payment.getAccountUuid().toString(), "FULL", List.of(), AMOUNT, "BUYER",
        "BUYER_REQUEST", null, Instant.now())));
  }

  private String status(Payment payment) {
    return jdbcTemplate.queryForObject("SELECT status FROM payments WHERE payment_uuid = ?",
        String.class, payment.getPaymentUuid().toString());
  }

  private long eventCount(Payment payment, String eventType) {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM payment_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = ?", Long.class,
        payment.getPaymentUuid().toString(), eventType);
  }
}
