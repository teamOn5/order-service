package com.teamon5.livepick.ordercoupon.application.dto;

import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import com.teamon5.livepick.ordercoupon.domain.model.OrderCoupon;
import java.math.BigDecimal;
import java.util.UUID;

// 다른 모듈에 쿠폰 모듈 enum을 노출하지 않도록 유형은 이름 문자열로 넘긴다.
public record OrderCouponInfo(Long orderShopId, String couponName, String issuerType,
    String discountType, Long fixedDiscountAmount, BigDecimal discountRate,
    Long maxDiscountAmount, long minimumOrderAmount, long discountAmount,
    String reservationStatus, UUID couponUuid, UUID issuedCouponUuid) {

  public static OrderCouponInfo from(OrderCoupon coupon) {
    DiscountPolicy policy = coupon.getDiscountPolicy();
    return new OrderCouponInfo(coupon.getOrderShopId(), coupon.getCouponName(),
        coupon.getIssuerType().name(), policy.discountType().name(),
        policy.fixedDiscountAmount(), policy.discountRate(), policy.maxDiscountAmount(),
        policy.minimumOrderAmount(), coupon.getDiscountAmount(),
        coupon.getReservationStatus().name(), coupon.getCouponUuid(),
        coupon.getIssuedCouponUuid());
  }
}
