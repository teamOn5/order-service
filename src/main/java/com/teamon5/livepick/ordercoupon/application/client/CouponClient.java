package com.teamon5.livepick.ordercoupon.application.client;

import com.teamon5.livepick.ordercoupon.application.client.dto.CouponQuote;
import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import java.util.List;
import java.util.UUID;

public interface CouponClient {

  // 회원 쿠폰을 쇼핑몰 주문 금액에 적용한 할인액을 계산한다.
  // 내 쿠폰이 아니거나, 다른 쇼핑몰 쿠폰이거나, 만료·사용됐거나, 최소 주문금액 미만이면
  // COUPON_NOT_APPLICABLE을 던진다.
  CouponQuote quote(UUID accountUuid, UUID userCouponUuid, UUID shopUuid, long orderAmount);

  // 전부 잡거나 전부 실패한다. 다른 주문이 잡은 쿠폰이 있으면 COUPON_ALREADY_RESERVED를 던진다.
  // 같은 orderUuid로 다시 요청하면 그대로 성공한다.
  void reserve(UUID orderUuid, UUID accountUuid, List<CouponReservation> coupons);

  // 주문의 예약을 모두 해제한다. 이미 해제했거나 예약이 없어도 성공한다.
  void release(UUID orderUuid);
}
