package com.teamon5.livepick.ordercompensation.application.service;

import com.teamon5.livepick.order.application.service.OrderReservationService;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationStatus;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationTarget;
import com.teamon5.livepick.ordercompensation.domain.model.OrderCompensation;
import com.teamon5.livepick.ordercompensation.domain.repository.OrderCompensationRepository;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponReservationService;
import java.time.Duration;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// 외부 호출 중에는 트랜잭션·락을 잡지 않는다. 선점과 결과 저장은 각각 짧은 트랜잭션으로 한다.
// 선점한 인스턴스가 결과를 저장하지 못하고 죽으면 임대가 끝난 뒤 다른 인스턴스가 다시 시도한다.
// 해제는 주문 단위 멱등이라 다시 호출해도 결과가 같다.
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderCompensationRetryServiceImpl implements OrderCompensationRetryService {

  // Feign 연결·응답 제한 시간(최대 5초)보다 넉넉히 둔다.
  static final Duration CLAIM_LEASE = Duration.ofMinutes(1);

  private final OrderCompensationRepository orderCompensationRepository;
  private final OrderReservationService orderReservationService;
  private final OrderCouponReservationService orderCouponReservationService;

  @Override
  public int retryDue(LocalDateTime now, int batchSize) {
    int processed = 0;
    for (OrderCompensation compensation : orderCompensationRepository.findDue(now, batchSize)) {
      if (orderCompensationRepository.claim(compensation.getCompensationUuid(), now,
          now.plus(CLAIM_LEASE))) {
        retry(compensation, now);
        processed++;
      }
    }
    return processed;
  }

  private void retry(OrderCompensation compensation, LocalDateTime now) {
    try {
      release(compensation.getTargetService(), compensation);
      compensation.markSucceeded();
    } catch (RuntimeException e) {
      compensation.recordFailure(e.getMessage(), now);
      logFailure(compensation, e);
    }
    orderCompensationRepository.save(compensation);
  }

  private void release(CompensationTarget target, OrderCompensation compensation) {
    switch (target) {
      case PRODUCT_STOCK -> orderReservationService.releaseStock(compensation.getOrderUuid());
      case COUPON -> orderCouponReservationService.release(compensation.getOrderUuid());
    }
  }

  private static void logFailure(OrderCompensation compensation, RuntimeException e) {
    if (compensation.getStatus() == CompensationStatus.GAVE_UP) {
      log.error("보상 재시도 횟수 초과, 운영자 확인 필요. compensationUuid={}, orderUuid={}, target={}",
          compensation.getCompensationUuid(), compensation.getOrderUuid(),
          compensation.getTargetService(), e);
      return;
    }
    log.warn("보상 재시도 실패. compensationUuid={}, retryCount={}, nextRetryAt={}",
        compensation.getCompensationUuid(), compensation.getRetryCount(),
        compensation.getNextRetryAt(), e);
  }
}
