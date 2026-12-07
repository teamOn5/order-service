package com.teamon5.livepick.ordercoupon.application.service;

import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponCommand;
import java.util.List;

public interface OrderCouponCommandService {

  // 주문 저장과 같은 트랜잭션에서 적용 쿠폰 스냅샷을 예약 상태로 저장한다.
  void saveAppliedCoupons(Long orderId, List<OrderCouponCommand> coupons);
}
