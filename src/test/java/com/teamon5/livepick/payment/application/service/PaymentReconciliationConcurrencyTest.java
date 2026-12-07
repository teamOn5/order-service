package com.teamon5.livepick.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import com.teamon5.livepick.payment.domain.repository.PaymentTransactionRepository;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentOutboxEventRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentPendingCancelRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentTransactionRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Import({PaymentReconciliationServiceImpl.class, PaymentApprovalServiceImpl.class,
    PaymentCancelServiceImpl.class, PaymentRepositoryImpl.class,
    PaymentTransactionRepositoryImpl.class, PaymentPendingCancelRepositoryImpl.class,
    PaymentEventPublishServiceImpl.class, PaymentOutboxEventRepositoryImpl.class})
class PaymentReconciliationConcurrencyTest extends MySqlIntegrationTest {

  private static final int INSTANCE_COUNT = 10;
  private static final long AMOUNT = 58_000L;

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
  void 여러_인스턴스가_같은_승인_거래를_동시에_보정해도_PaymentApproved는_한_건이다()
      throws Exception {
    LocalDateTime now = LocalDateTime.now();
    Payment payment = Payment.create(UUID.randomUUID(), UUID.randomUUID(), "머그", AMOUNT,
        now.minusMinutes(20));
    payment.startApproval("pk-" + UUID.randomUUID(), AMOUNT, now.minusMinutes(10));
    Payment processing = paymentRepository.save(payment);
    PaymentTransaction approve = PaymentTransaction.approve(processing.getId(), AMOUNT,
        now.minusMinutes(10));
    approve.markUnknown(null, "timeout");
    PaymentTransaction unknown = transactionRepository.save(approve);
    given(paymentGatewayClient.getPayment(processing.getPaymentKey()))
        .willAnswer(invocation -> {
          Thread.sleep(50);
          return PaymentGatewayResult.success(new PaymentGatewayPayment(
              processing.getPaymentKey(), "txkey", processing.getPaymentUuid().toString(),
              "DONE", "카드", AMOUNT, AMOUNT, now, "https://receipt", List.of()));
        });
    List<Callable<Object>> instances = new ArrayList<>();
    for (int i = 0; i < INSTANCE_COUNT; i++) {
      instances.add(() -> {
        reconciliationService.reconcile(unknown.getTransactionUuid(), now);
        return null;
      });
    }

    List<Throwable> results = ConcurrentRunner.run(instances);

    // 늦게 반영하려던 쪽은 결제 버전 충돌이나 교착으로 롤백되고, 퍼사드가 건너뛴다.
    assertThat(results).allSatisfy(result -> assertThat(result).satisfiesAnyOf(
        r -> assertThat(r).isNull(),
        r -> assertThat(r).isInstanceOf(ConcurrencyFailureException.class)));
    assertThat(jdbcTemplate.queryForObject(
        "SELECT status FROM payments WHERE payment_uuid = ?", String.class,
        processing.getPaymentUuid().toString())).isEqualTo("APPROVED");
    assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM payment_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = 'PaymentApproved'", Long.class,
        processing.getPaymentUuid().toString())).isOne();
    assertThat(jdbcTemplate.queryForObject(
        "SELECT status FROM payment_transactions WHERE transaction_uuid = ?", String.class,
        unknown.getTransactionUuid().toString())).isEqualTo("SUCCEEDED");
  }
}
