package com.teamon5.livepick.payment.infrastructure.scheduler;

import com.teamon5.livepick.payment.application.facade.PaymentPendingCancelFacade;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 여러 인스턴스가 함께 돌아도 환불 거래 유니크와 낙관적 락으로 같은 요청은 한 번만 처리된다.
@Component
@ConditionalOnProperty(name = "payment.pending-cancel.enabled", havingValue = "true",
    matchIfMissing = true)
public class PaymentPendingCancelScheduler {

  private final PaymentPendingCancelFacade paymentPendingCancelFacade;
  private final int batchSize;

  public PaymentPendingCancelScheduler(PaymentPendingCancelFacade paymentPendingCancelFacade,
      @Value("${payment.pending-cancel.batch-size:100}") int batchSize) {
    this.paymentPendingCancelFacade = paymentPendingCancelFacade;
    this.batchSize = batchSize;
  }

  @Scheduled(fixedDelayString = "${payment.pending-cancel.fixed-delay:10s}")
  public void process() {
    paymentPendingCancelFacade.processDue(LocalDateTime.now(), batchSize);
  }
}
