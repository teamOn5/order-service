package com.teamon5.livepick.payment.application.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.payment.application.service.PaymentFailureService;
import com.teamon5.livepick.payment.domain.model.Payment;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;

@ExtendWith(MockitoExtension.class)
class PaymentFailureFacadeTest {

  @Mock
  private PaymentFailureService failureService;

  @InjectMocks
  private PaymentFailureFacade facade;

  @Test
  void 다른_요청과_충돌하면_한_번_다시_읽어_현재_상태를_돌려준다() {
    Payment payment = Payment.create(UUID.randomUUID(), UUID.randomUUID(), "머그", 1_000L,
        LocalDateTime.now());
    given(failureService.fail(any(), any(), any(), any(), any()))
        .willThrow(new OptimisticLockingFailureException("충돌"))
        .willReturn(payment);

    assertThat(facade.fail(UUID.randomUUID(), payment.getPaymentUuid(), "PAY_PROCESS_ABORTED",
        null)).isSameAs(payment);
    verify(failureService, times(2)).fail(any(), any(), any(), any(), any());
  }
}
