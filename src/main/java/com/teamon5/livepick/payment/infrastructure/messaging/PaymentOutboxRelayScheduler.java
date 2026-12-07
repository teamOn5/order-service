package com.teamon5.livepick.payment.infrastructure.messaging;

import com.teamon5.livepick.payment.application.service.PaymentOutboxRelayService;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 여러 인스턴스가 함께 돌아도 건 단위 선점(claim)으로 같은 건은 한 인스턴스만 보낸다.
@Component
@ConditionalOnProperty(name = "payment.outbox.relay.enabled", havingValue = "true",
    matchIfMissing = true)
public class PaymentOutboxRelayScheduler {

  private final PaymentOutboxRelayService paymentOutboxRelayService;
  private final int batchSize;

  public PaymentOutboxRelayScheduler(PaymentOutboxRelayService paymentOutboxRelayService,
      @Value("${payment.outbox.relay.batch-size:100}") int batchSize) {
    this.paymentOutboxRelayService = paymentOutboxRelayService;
    this.batchSize = batchSize;
  }

  @Scheduled(fixedDelayString = "${payment.outbox.relay.fixed-delay:1s}")
  public void relay() {
    paymentOutboxRelayService.relayDue(LocalDateTime.now(), batchSize);
  }
}
