package com.teamon5.livepick.ordercoupon.application.service;

import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import java.util.List;
import java.util.UUID;

// coupon-service 호출만 하므로 트랜잭션을 열지 않는다. 주문 저장 트랜잭션 밖에서 호출한다.
public interface OrderCouponReservationService {

  // 쓸 수 없는 쿠폰이면 COUPON_NOT_APPLICABLE(400)을 던진다.
  CouponDiscount quote(UUID accountUuid, UUID userCouponUuid, UUID shopUuid, long orderAmount);

  // 전부 잡거나 전부 실패한다. 다른 주문이 잡은 쿠폰이면 COUPON_ALREADY_RESERVED(409)를 던진다.
  void reserve(UUID orderUuid, UUID accountUuid, List<CouponReservation> coupons);

  void release(UUID orderUuid);
}
