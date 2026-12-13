package com.teamon5.livepick.payment.application.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import com.teamon5.livepick.payment.application.service.PaymentApprovalServiceImpl;
import com.teamon5.livepick.payment.application.service.PaymentEventPublishServiceImpl;
import com.teamon5.livepick.payment.application.service.PaymentFailureServiceImpl;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Import({PaymentFailureFacade.class, PaymentFailureServiceImpl.class,
    PaymentConfirmFacade.class, PaymentApprovalServiceImpl.class, PaymentRepositoryImpl.class,
    PaymentTransactionRepositoryImpl.class, PaymentEventPublishServiceImpl.class,
    PaymentOutboxEventRepositoryImpl.class})
class PaymentFailConcurrencyTest extends MySqlIntegrationTest {

  private static final int REQUEST_COUNT = 10;
  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final long AMOUNT = 58_000L;

  @Autowired
  private PaymentFailureFacade failureFacade;

  @Autowired
  private PaymentConfirmFacade confirmFacade;

  @Autowired
  private PaymentRepository paymentRepository;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @MockitoBean
  private PaymentGatewayClient paymentGatewayClient;

  @Test
  void 같은_실패를_동시에_여러_번_받아도_PaymentFailed는_한_건이다() throws Exception {
    Payment payment = savePayment();
    List<Callable<Object>> requests = new ArrayList<>();
    for (int i = 0; i < REQUEST_COUNT; i++) {
      requests.add(() -> failureFacade.fail(ACCOUNT, payment.getPaymentUuid(),
          "PAY_PROCESS_ABORTED", null));
    }

    assertThat(ConcurrentRunner.run(requests)).containsOnlyNulls();

    assertThat(status(payment)).isEqualTo("FAILED");
    assertThat(eventCount(payment, "PaymentFailed")).isOne();
  }

  @RepeatedTest(5)
  void 실패와_승인_시작이_겹치면_한쪽만_반영된다() throws Exception {
    Payment payment = savePayment();
    String paymentKey = "tgen_" + UUID.randomUUID();
    given(paymentGatewayClient.confirm(anyString(), any(), anyLong(), any()))
        .willReturn(PaymentGatewayResult.success(new PaymentGatewayPayment(paymentKey, "txkey",
            payment.getPaymentUuid().toString(), "DONE", "카드", AMOUNT, AMOUNT,
            LocalDateTime.now(), "https://receipt", List.of())));

    List<Throwable> results = ConcurrentRunner.run(List.<Callable<Object>>of(
        () -> confirmFacade.confirm(ACCOUNT, payment.getPaymentUuid(), paymentKey, AMOUNT),
        () -> failureFacade.fail(ACCOUNT, payment.getPaymentUuid(), "PAY_PROCESS_ABORTED",
            null)));

    assertThat(results.get(1)).isNull();
    String status = status(payment);
    assertThat(status).isIn("APPROVED", "FAILED");
    if (status.equals("FAILED")) {
      assertThat(((BusinessException) results.get(0)).getErrorCode())
          .isEqualTo(PaymentErrorCode.INVALID_PAYMENT_STATUS);
      verify(paymentGatewayClient, never()).confirm(anyString(), any(), anyLong(), any());
      assertThat(eventCount(payment, "PaymentFailed")).isOne();
    } else {
      assertThat(results.get(0)).isNull();
      assertThat(eventCount(payment, "PaymentFailed")).isZero();
      assertThat(eventCount(payment, "PaymentApproved")).isOne();
    }
  }

  private Payment savePayment() {
    return paymentRepository.save(Payment.create(UUID.randomUUID(), ACCOUNT, "머그", AMOUNT,
        LocalDateTime.now().minusMinutes(1)));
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
