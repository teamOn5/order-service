package com.teamon5.livepick.payment.application.facade;

import com.teamon5.livepick.payment.application.service.PaymentFailureService;
import com.teamon5.livepick.payment.domain.model.Payment;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PaymentFailureFacade {

  private final PaymentFailureService paymentFailureService;

  // 승인 시작과 동시에 바뀌어 충돌하면 다시 읽어서, 앞선 요청이 바꾼 상태를 그대로 돌려준다.
  public Payment fail(UUID accountUuid, UUID paymentUuid, String failCode, String failMessage) {
    try {
      return paymentFailureService.fail(accountUuid, paymentUuid, failCode, failMessage,
          LocalDateTime.now());
    } catch (OptimisticLockingFailureException e) {
      return paymentFailureService.fail(accountUuid, paymentUuid, failCode, failMessage,
          LocalDateTime.now());
    }
  }
}
