package com.teamon5.livepick.ordercoupon.application.dto;

import com.teamon5.livepick.ordercoupon.application.client.dto.CouponQuote;
import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import java.math.BigDecimal;
import java.util.UUID;

// 쇼핑몰 주문 하나에 적용한 쿠폰 스냅샷이다.
// 다른 모듈에 쿠폰 모듈 도메인 타입을 노출하지 않도록 할인 유형은 이름 문자열로 받는다.
public record OrderCouponCommand(Long orderShopId, UUID couponUuid, UUID userCouponUuid,
    String couponName, String couponDescription, String discountType, Long fixedDiscountAmount,
    BigDecimal discountRate, Long maxDiscountAmount, long minimumOrderAmount,
    long discountAmount) {

  public static OrderCouponCommand of(Long orderShopId, CouponQuote quote) {
    DiscountPolicy policy = quote.discountPolicy();
    return new OrderCouponCommand(orderShopId, quote.couponUuid(), quote.userCouponUuid(),
        quote.couponName(), quote.couponDescription(), policy.discountType().name(),
        policy.fixedDiscountAmount(), policy.discountRate(), policy.maxDiscountAmount(),
        policy.minimumOrderAmount(), quote.discountAmount());
  }
}
