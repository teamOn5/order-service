package com.teamon5.livepick.orderevent.infrastructure.messaging;

import com.teamon5.livepick.orderevent.application.service.OrderOutboxRelayService;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 여러 인스턴스가 함께 돌아도 건 단위 선점(claim)으로 같은 건은 한 인스턴스만 보낸다.
@Component
@ConditionalOnProperty(name = "order.outbox.relay.enabled", havingValue = "true",
    matchIfMissing = true)
public class OrderOutboxRelayScheduler {

  private final OrderOutboxRelayService orderOutboxRelayService;
  private final int batchSize;

  public OrderOutboxRelayScheduler(OrderOutboxRelayService orderOutboxRelayService,
      @Value("${order.outbox.relay.batch-size:100}") int batchSize) {
    this.orderOutboxRelayService = orderOutboxRelayService;
    this.batchSize = batchSize;
  }

  @Scheduled(fixedDelayString = "${order.outbox.relay.fixed-delay:1s}")
  public void relay() {
    orderOutboxRelayService.relayDue(LocalDateTime.now(), batchSize);
  }
}
