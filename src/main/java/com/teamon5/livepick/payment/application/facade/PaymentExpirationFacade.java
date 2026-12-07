package com.teamon5.livepick.payment.application.facade;

import com.teamon5.livepick.payment.application.service.PaymentExpirationService;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

// 한 건이 실패해도 나머지는 만료시키도록 건마다 따로 트랜잭션을 연다.
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentExpirationFacade {

  private final PaymentRepository paymentRepository;
  private final PaymentExpirationService paymentExpirationService;

  public int expireDue(LocalDateTime now, int batchSize) {
    int expired = 0;
    for (UUID paymentUuid : paymentRepository.findExpiredReadyPaymentUuids(now, batchSize)) {
      if (expireOne(paymentUuid, now)) {
        expired++;
      }
    }
    return expired;
  }

  // 버전 충돌은 승인 시작이나 다른 인스턴스가 먼저 바꾼 것이므로 건너뛰고, 아직 READY면 다음 실행에서 다시 본다.
  private boolean expireOne(UUID paymentUuid, LocalDateTime now) {
    try {
      return paymentExpirationService.expire(paymentUuid, now);
    } catch (OptimisticLockingFailureException e) {
      log.info("다른 요청이 먼저 바꾼 결제라 만료를 건너뜁니다. paymentUuid={}", paymentUuid);
      return false;
    } catch (RuntimeException e) {
      log.error("결제 만료 처리 실패. paymentUuid={}", paymentUuid, e);
      return false;
    }
  }
}
