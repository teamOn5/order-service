package com.teamon5.livepick.ordercoupon.application.dto;

import com.teamon5.livepick.ordercoupon.domain.model.OrderCoupon;

// 다른 모듈에 쿠폰 모듈 enum을 노출하지 않도록 유형은 이름 문자열로 넘긴다.
public record OrderCouponInfo(Long orderShopId, String couponName, String issuerType,
    String discountType, long discountValue, long discountAmount, String reservationStatus) {

  public static OrderCouponInfo from(OrderCoupon coupon) {
    return new OrderCouponInfo(coupon.getOrderShopId(), coupon.getCouponName(),
        coupon.getIssuerType().name(), coupon.getDiscountType().name(),
        coupon.getDiscountValue(), coupon.getDiscountAmount(),
        coupon.getReservationStatus().name());
  }
}
