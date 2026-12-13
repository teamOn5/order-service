package com.teamon5.livepick.payment.application.facade;

import com.teamon5.livepick.payment.application.service.PaymentReconciliationService;
import com.teamon5.livepick.payment.domain.repository.PaymentTransactionRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Component;

// 한 건이 실패해도 나머지는 보정하도록 건마다 따로 트랜잭션을 연다.
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentReconciliationFacade {

  private final PaymentTransactionRepository paymentTransactionRepository;
  private final PaymentReconciliationService paymentReconciliationService;

  public int reconcileDue(LocalDateTime now, int batchSize) {
    List<UUID> targets = paymentTransactionRepository.findReconcileTargetUuids(now, batchSize);
    for (UUID transactionUuid : targets) {
      reconcileOne(transactionUuid, now);
    }
    return targets.size();
  }

  // 충돌은 다른 인스턴스나 승인 요청이 먼저 결과를 반영한 것이므로 건너뛴다.
  // 그 밖의 오류로 롤백되면 확인 횟수도 오르지 않으므로 다음 실행에서 다시 본다.
  private void reconcileOne(UUID transactionUuid, LocalDateTime now) {
    try {
      paymentReconciliationService.reconcile(transactionUuid, now);
    } catch (ConcurrencyFailureException e) {
      log.info("다른 요청이 먼저 반영한 거래라 보정을 건너뜁니다. transactionUuid={}",
          transactionUuid);
    } catch (RuntimeException e) {
      log.error("PG 결과 보정 실패. transactionUuid={}", transactionUuid, e);
    }
  }
}
