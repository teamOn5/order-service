package com.teamon5.livepick.payment.application.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.payment.application.service.PaymentReconciliationService;
import com.teamon5.livepick.payment.domain.repository.PaymentTransactionRepository;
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
class PaymentReconciliationFacadeTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

  @Mock
  private PaymentTransactionRepository transactionRepository;

  @Mock
  private PaymentReconciliationService reconciliationService;

  @InjectMocks
  private PaymentReconciliationFacade facade;

  @Test
  void 충돌하거나_실패한_거래는_건너뛰고_나머지를_계속_보정한다() {
    UUID conflicted = UUID.randomUUID();
    UUID broken = UUID.randomUUID();
    UUID next = UUID.randomUUID();
    given(transactionRepository.findReconcileTargetUuids(NOW, 100))
        .willReturn(List.of(conflicted, broken, next));
    willThrow(new OptimisticLockingFailureException("충돌"))
        .given(reconciliationService).reconcile(conflicted, NOW);
    willThrow(new IllegalStateException("오류"))
        .given(reconciliationService).reconcile(broken, NOW);

    assertThat(facade.reconcileDue(NOW, 100)).isEqualTo(3);
    verify(reconciliationService).reconcile(next, NOW);
  }
}
