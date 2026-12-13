package com.teamon5.livepick.payment.application.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.payment.application.service.PaymentPendingCancelService;
import com.teamon5.livepick.payment.domain.repository.PaymentPendingCancelRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

@ExtendWith(MockitoExtension.class)
class PaymentPendingCancelFacadeTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

  @Mock
  private PaymentPendingCancelRepository pendingCancelRepository;

  @Mock
  private PaymentPendingCancelService pendingCancelService;

  @InjectMocks
  private PaymentPendingCancelFacade facade;

  @Test
  void 고른_대기_요청을_하나씩_처리하고_처리한_건수를_돌려준다() {
    given(pendingCancelRepository.findWaitingIdsOfSettledPayments(100))
        .willReturn(List.of(1L, 2L));
    given(pendingCancelService.process(1L, NOW)).willReturn(true);
    given(pendingCancelService.process(2L, NOW)).willReturn(false);

    assertThat(facade.processDue(NOW, 100)).isOne();
  }

  @Test
  void 충돌하거나_실패한_건은_건너뛰고_나머지를_계속_처리한다() {
    given(pendingCancelRepository.findWaitingIdsOfSettledPayments(100))
        .willReturn(List.of(1L, 2L, 3L, 4L));
    given(pendingCancelService.process(1L, NOW))
        .willThrow(new OptimisticLockingFailureException("충돌"));
    given(pendingCancelService.process(2L, NOW))
        .willThrow(new DataIntegrityViolationException("중복 환불 거래"));
    given(pendingCancelService.process(3L, NOW)).willThrow(new IllegalStateException("오류"));
    given(pendingCancelService.process(4L, NOW)).willReturn(true);

    assertThat(facade.processDue(NOW, 100)).isOne();
    verify(pendingCancelService).process(4L, NOW);
  }
}
