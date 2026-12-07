package com.teamon5.livepick.payment.application.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import com.teamon5.livepick.payment.application.service.PaymentApprovalServiceImpl;
import com.teamon5.livepick.payment.application.service.PaymentEventPublishServiceImpl;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentOutboxEventRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentTransactionRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Import({PaymentConfirmFacade.class, PaymentApprovalServiceImpl.class,
    PaymentRepositoryImpl.class, PaymentTransactionRepositoryImpl.class,
    PaymentEventPublishServiceImpl.class, PaymentOutboxEventRepositoryImpl.class})
class PaymentConfirmConcurrencyTest extends MySqlIntegrationTest {

  private static final int REQUEST_COUNT = 10;
  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final long AMOUNT = 58_000L;

  @Autowired
  private PaymentConfirmFacade facade;

  @Autowired
  private PaymentRepository paymentRepository;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @MockitoBean
  private PaymentGatewayClient paymentGatewayClient;

  @Test
  void 승인을_연달아_눌러도_PG_승인은_한_번만_요청하고_PaymentApproved도_한_건이다()
      throws Exception {
    Payment payment = savePayment();
    String paymentKey = "tgen_" + UUID.randomUUID();
    givenApproved(payment, paymentKey);
    List<Callable<Object>> requests = new ArrayList<>();
    for (int i = 0; i < REQUEST_COUNT; i++) {
      requests.add(() -> facade.confirm(ACCOUNT, payment.getPaymentUuid(), paymentKey, AMOUNT));
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    verify(paymentGatewayClient, times(1)).confirm(anyString(), any(), anyLong(), any());
    assertThat(results).filteredOn(result -> result != null).allSatisfy(result ->
        assertThat(((BusinessException) result).getErrorCode())
            .isEqualTo(PaymentErrorCode.PAYMENT_IN_PROGRESS));
    assertThat(status(payment)).isEqualTo("APPROVED");
    assertThat(count("payment_transactions t JOIN payments p ON p.id = t.payment_id"
        + " WHERE p.payment_uuid = ?", payment)).isOne();
    assertThat(count("payment_outbox WHERE event_type = 'PaymentApproved'"
        + " AND aggregate_uuid = ?", payment)).isOne();
  }

  @RepeatedTest(5)
  void 승인_시작과_만료가_겹치면_한쪽만_반영된다() throws Exception {
    Payment payment = savePayment();
    String paymentKey = "tgen_" + UUID.randomUUID();
    givenApproved(payment, paymentKey);
    LocalDateTime afterExpiry = payment.getExpiresAt().plusSeconds(1);

    List<Throwable> results = ConcurrentRunner.run(List.<Callable<Object>>of(
        () -> facade.confirm(ACCOUNT, payment.getPaymentUuid(), paymentKey, AMOUNT),
        () -> {
          new TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
            Payment found = paymentRepository.findByPaymentUuid(payment.getPaymentUuid())
                .orElseThrow();
            found.expire(afterExpiry);
            paymentRepository.save(found);
          });
          return null;
        }));

    String status = status(payment);
    assertThat(status).isIn("APPROVED", "EXPIRED");
    if (status.equals("EXPIRED")) {
      assertThat(((BusinessException) results.get(0)).getErrorCode())
          .isEqualTo(PaymentErrorCode.INVALID_PAYMENT_STATUS);
      verify(paymentGatewayClient, never()).confirm(anyString(), any(), anyLong(), any());
    } else {
      assertThat(results.get(0)).isNull();
      assertThat(results.get(1)).isInstanceOfAny(OptimisticLockingFailureException.class,
          BusinessException.class);
      assertThat(count("payment_outbox WHERE event_type = 'PaymentApproved'"
          + " AND aggregate_uuid = ?", payment)).isOne();
    }
  }

  private Payment savePayment() {
    return paymentRepository.save(Payment.create(UUID.randomUUID(), ACCOUNT, "머그", AMOUNT,
        LocalDateTime.now().minusMinutes(1)));
  }

  private void givenApproved(Payment payment, String paymentKey) {
    given(paymentGatewayClient.confirm(anyString(), any(), anyLong(), any()))
        .willReturn(PaymentGatewayResult.success(new PaymentGatewayPayment(paymentKey, "txkey",
            payment.getPaymentUuid().toString(), "DONE", "카드", AMOUNT, AMOUNT,
            LocalDateTime.now(), "https://receipt", List.of())));
  }

  private String status(Payment payment) {
    return jdbcTemplate.queryForObject("SELECT status FROM payments WHERE payment_uuid = ?",
        String.class, payment.getPaymentUuid().toString());
  }

  private long count(String fromWhere, Payment payment) {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + fromWhere, Long.class,
        payment.getPaymentUuid().toString());
  }
}
