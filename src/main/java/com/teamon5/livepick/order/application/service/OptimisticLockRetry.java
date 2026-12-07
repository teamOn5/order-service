package com.teamon5.livepick.order.application.service;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.util.function.Supplier;
import org.springframework.dao.OptimisticLockingFailureException;

// 사용자 요청이 다른 주문 변경(결제 승인, 취소, 배송)과 겹친 것만으로 실패하지 않도록
// 주문을 다시 읽어 한 번 더 처리하고, 그래도 충돌하면 409로 응답한다.
final class OptimisticLockRetry {

  private OptimisticLockRetry() {
  }

  static <T> T retryOnce(Supplier<T> request) {
    try {
      return request.get();
    } catch (OptimisticLockingFailureException first) {
      try {
        return request.get();
      } catch (OptimisticLockingFailureException again) {
        throw new BusinessException(OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION, again);
      }
    }
  }
}
