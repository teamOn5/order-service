package com.teamon5.livepick.payment.infrastructure.scheduler;

import com.teamon5.livepick.payment.application.facade.PaymentReconciliationFacade;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 여러 인스턴스가 같은 거래를 보정해도 같은 멱등 키로 토스를 부르고 결제의 낙관적 락으로
// 결과는 한 번만 반영된다.
@Component
@ConditionalOnProperty(name = "payment.reconciliation.enabled", havingValue = "true",
    matchIfMissing = true)
public class PaymentReconciliationScheduler {

  private final PaymentReconciliationFacade paymentReconciliationFacade;
  private final int batchSize;

  public PaymentReconciliationScheduler(PaymentReconciliationFacade paymentReconciliationFacade,
      @Value("${payment.reconciliation.batch-size:100}") int batchSize) {
    this.paymentReconciliationFacade = paymentReconciliationFacade;
    this.batchSize = batchSize;
  }

  @Scheduled(fixedDelayString = "${payment.reconciliation.fixed-delay:1m}")
  public void reconcile() {
    paymentReconciliationFacade.reconcileDue(LocalDateTime.now(), batchSize);
  }
}
