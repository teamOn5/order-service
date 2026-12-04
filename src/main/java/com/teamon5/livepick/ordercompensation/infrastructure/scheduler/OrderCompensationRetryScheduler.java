package com.teamon5.livepick.ordercompensation.infrastructure.scheduler;

import com.teamon5.livepick.ordercompensation.application.service.OrderCompensationRetryService;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 여러 인스턴스가 함께 돌아도 건 단위 선점(claim)으로 같은 건은 한 인스턴스만 처리한다.
@Component
@ConditionalOnProperty(name = "order.compensation.retry.enabled", havingValue = "true",
    matchIfMissing = true)
public class OrderCompensationRetryScheduler {

  private final OrderCompensationRetryService orderCompensationRetryService;
  private final int batchSize;

  public OrderCompensationRetryScheduler(
      OrderCompensationRetryService orderCompensationRetryService,
      @Value("${order.compensation.retry.batch-size:50}") int batchSize) {
    this.orderCompensationRetryService = orderCompensationRetryService;
    this.batchSize = batchSize;
  }

  @Scheduled(fixedDelayString = "${order.compensation.retry.fixed-delay:10s}")
  public void retry() {
    orderCompensationRetryService.retryDue(LocalDateTime.now(), batchSize);
  }
}
