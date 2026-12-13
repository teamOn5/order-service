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
import com.teamon5.livepick.payment.application.service.PaymentExpirationServiceImpl;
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

@Import({PaymentExpirationFacade.class, PaymentExpirationServiceImpl.class,
    PaymentConfirmFacade.class, PaymentApprovalServiceImpl.class, PaymentRepositoryImpl.class,
    PaymentTransactionRepositoryImpl.class, PaymentEventPublishServiceImpl.class,
    PaymentOutboxEventRepositoryImpl.class})
class PaymentExpirationConcurrencyTest extends MySqlIntegrationTest {

  private static final int INSTANCE_COUNT = 10;
  private static final int PAYMENT_COUNT = 5;
  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final long AMOUNT = 58_000L;
  // 대상 조회에 다른 테스트의 데이터가 섞이지 않도록 아주 오래된 시각을 쓴다.
  private static final LocalDateTime OLD_ORDERED_AT = LocalDateTime.of(1972, 1, 1, 0, 0);

  @Autowired
  private PaymentExpirationFacade expirationFacade;

  @Autowired
  private PaymentConfirmFacade confirmFacade;

  @Autowired
  private PaymentRepository paymentRepository;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @MockitoBean
  private PaymentGatewayClient paymentGatewayClient;

  @Test
  void 여러_인스턴스가_동시에_만료시켜도_결제마다_PaymentCanceled는_한_건이다() throws Exception {
    List<Payment> payments = new ArrayList<>();
    for (int i = 0; i < PAYMENT_COUNT; i++) {
      payments.add(savePayment(OLD_ORDERED_AT));
    }
    LocalDateTime now = OLD_ORDERED_AT.plus(Payment.PAYMENT_WINDOW);
    List<Callable<Object>> instances = new ArrayList<>();
    for (int i = 0; i < INSTANCE_COUNT; i++) {
      instances.add(() -> expirationFacade.expireDue(now, 100));
    }

    assertThat(ConcurrentRunner.run(instances)).containsOnlyNulls();

    for (Payment payment : payments) {
      assertThat(status(payment)).isEqualTo("EXPIRED");
      assertThat(eventCount(payment, "PaymentCanceled")).isOne();
    }
  }

  @RepeatedTest(5)
  void 만료와_승인_시작이_겹치면_한쪽만_반영된다() throws Exception {
    Payment payment = savePayment(LocalDateTime.now().minusMinutes(1));
    String paymentKey = "tgen_" + UUID.randomUUID();
    given(paymentGatewayClient.confirm(anyString(), any(), anyLong(), any()))
        .willReturn(PaymentGatewayResult.success(new PaymentGatewayPayment(paymentKey, "txkey",
            payment.getPaymentUuid().toString(), "DONE", "카드", AMOUNT, AMOUNT,
            LocalDateTime.now(), "https://receipt", List.of())));
    // 승인 요청 시각에는 아직 결제 가능하고, 스케줄러 시각에는 만료된 상황을 만든다.
    LocalDateTime schedulerNow = payment.getExpiresAt();

    List<Throwable> results = ConcurrentRunner.run(List.<Callable<Object>>of(
        () -> confirmFacade.confirm(ACCOUNT, payment.getPaymentUuid(), paymentKey, AMOUNT),
        () -> expirationFacade.expireDue(schedulerNow, Integer.MAX_VALUE)));

    assertThat(results.get(1)).isNull();
    String status = status(payment);
    assertThat(status).isIn("APPROVED", "EXPIRED");
    if (status.equals("EXPIRED")) {
      assertThat(((BusinessException) results.get(0)).getErrorCode())
          .isEqualTo(PaymentErrorCode.INVALID_PAYMENT_STATUS);
      verify(paymentGatewayClient, never()).confirm(anyString(), any(), anyLong(), any());
      assertThat(eventCount(payment, "PaymentCanceled")).isOne();
    } else {
      assertThat(results.get(0)).isNull();
      assertThat(eventCount(payment, "PaymentCanceled")).isZero();
      assertThat(eventCount(payment, "PaymentApproved")).isOne();
    }
  }

  private Payment savePayment(LocalDateTime orderedAt) {
    return paymentRepository.save(Payment.create(UUID.randomUUID(), ACCOUNT, "머그", AMOUNT,
        orderedAt));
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
