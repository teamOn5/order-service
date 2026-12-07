package com.teamon5.livepick.payment.application.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.payment.application.service.PaymentExpirationService;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;

@ExtendWith(MockitoExtension.class)
class PaymentExpirationFacadeTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 10, 30);

  @Mock
  private PaymentRepository paymentRepository;

  @Mock
  private PaymentExpirationService expirationService;

  @InjectMocks
  private PaymentExpirationFacade facade;

  @Test
  void 고른_결제를_하나씩_만료시키고_만료한_건수를_돌려준다() {
    UUID expired = UUID.randomUUID();
    UUID alreadyChanged = UUID.randomUUID();
    given(paymentRepository.findExpiredReadyPaymentUuids(NOW, 100))
        .willReturn(List.of(expired, alreadyChanged));
    given(expirationService.expire(expired, NOW)).willReturn(true);
    given(expirationService.expire(alreadyChanged, NOW)).willReturn(false);

    assertThat(facade.expireDue(NOW, 100)).isOne();
  }

  @Test
  void 충돌하거나_실패한_건은_건너뛰고_나머지를_계속_만료시킨다() {
    UUID conflicted = UUID.randomUUID();
    UUID broken = UUID.randomUUID();
    UUID next = UUID.randomUUID();
    given(paymentRepository.findExpiredReadyPaymentUuids(NOW, 100))
        .willReturn(List.of(conflicted, broken, next));
    given(expirationService.expire(conflicted, NOW))
        .willThrow(new OptimisticLockingFailureException("충돌"));
    given(expirationService.expire(broken, NOW)).willThrow(new IllegalStateException("오류"));
    given(expirationService.expire(next, NOW)).willReturn(true);

    assertThat(facade.expireDue(NOW, 100)).isOne();
    verify(expirationService).expire(next, NOW);
  }
}
