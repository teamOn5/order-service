package com.teamon5.livepick.payment.application.facade;

import com.teamon5.livepick.payment.application.service.PaymentPendingCancelService;
import com.teamon5.livepick.payment.domain.repository.PaymentPendingCancelRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

// 한 건이 실패해도 나머지는 처리하도록 건마다 따로 트랜잭션을 연다.
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentPendingCancelFacade {

  private final PaymentPendingCancelRepository paymentPendingCancelRepository;
  private final PaymentPendingCancelService paymentPendingCancelService;

  public int processDue(LocalDateTime now, int batchSize) {
    int processed = 0;
    for (Long id : paymentPendingCancelRepository.findWaitingIdsOfSettledPayments(batchSize)) {
      if (processOne(id, now)) {
        processed++;
      }
    }
    return processed;
  }

  // 충돌은 다른 인스턴스가 같은 요청을 먼저 처리한 것이므로 건너뛴다. 남아 있으면 다음 실행에서 다시 본다.
  private boolean processOne(Long id, LocalDateTime now) {
    try {
      return paymentPendingCancelService.process(id, now);
    } catch (ConcurrencyFailureException | DataIntegrityViolationException e) {
      log.info("다른 요청이 먼저 처리한 취소 대기 요청이라 건너뜁니다. pendingCancelId={}", id);
      return false;
    } catch (RuntimeException e) {
      log.error("승인 중 취소 요청 처리 실패. pendingCancelId={}", id, e);
      return false;
    }
  }
}
