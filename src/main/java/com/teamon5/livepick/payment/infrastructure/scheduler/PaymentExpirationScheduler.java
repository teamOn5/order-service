package com.teamon5.livepick.payment.infrastructure.scheduler;

import com.teamon5.livepick.payment.application.facade.PaymentExpirationFacade;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 여러 인스턴스가 함께 돌아도 낙관적 락으로 같은 결제는 한 번만 만료된다.
@Component
@ConditionalOnProperty(name = "payment.expiration.enabled", havingValue = "true",
    matchIfMissing = true)
public class PaymentExpirationScheduler {

  private final PaymentExpirationFacade paymentExpirationFacade;
  private final int batchSize;

  public PaymentExpirationScheduler(PaymentExpirationFacade paymentExpirationFacade,
      @Value("${payment.expiration.batch-size:100}") int batchSize) {
    this.paymentExpirationFacade = paymentExpirationFacade;
    this.batchSize = batchSize;
  }

  @Scheduled(fixedDelayString = "${payment.expiration.fixed-delay:10s}")
  public void expire() {
    paymentExpirationFacade.expireDue(LocalDateTime.now(), batchSize);
  }
}
