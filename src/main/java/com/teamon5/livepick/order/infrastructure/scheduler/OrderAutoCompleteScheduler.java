package com.teamon5.livepick.order.infrastructure.scheduler;

import com.teamon5.livepick.order.application.service.OrderCompleteService;
import java.time.Duration;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 여러 인스턴스가 같은 주문을 함께 확정하려 해도 낙관적 락으로 한쪽만 반영되고 이벤트도 한 건만 남는다.
@Component
@ConditionalOnProperty(name = "order.auto-complete.enabled", havingValue = "true",
    matchIfMissing = true)
public class OrderAutoCompleteScheduler {

  private final OrderCompleteService orderCompleteService;
  private final Duration after;
  private final int batchSize;

  public OrderAutoCompleteScheduler(OrderCompleteService orderCompleteService,
      @Value("${order.auto-complete.after:7d}") Duration after,
      @Value("${order.auto-complete.batch-size:100}") int batchSize) {
    this.orderCompleteService = orderCompleteService;
    this.after = after;
    this.batchSize = batchSize;
  }

  @Scheduled(fixedDelayString = "${order.auto-complete.fixed-delay:1h}")
  public void complete() {
    orderCompleteService.autoComplete(LocalDateTime.now().minus(after), batchSize);
  }
}
