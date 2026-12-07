package com.teamon5.livepick.ordercoupon.application.dto;

import com.teamon5.livepick.ordercoupon.application.client.dto.CouponQuote;
import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import java.math.BigDecimal;
import java.util.UUID;

// 쇼핑몰 주문 금액에 쿠폰을 적용한 결과다. 주문 저장 후 그대로 쿠폰 스냅샷이 된다.
// 다른 모듈에 쿠폰 모듈 도메인 타입을 노출하지 않도록 할인 유형은 이름 문자열로 넘긴다.
public record CouponDiscount(UUID couponUuid, UUID userCouponUuid, String couponName,
    String couponDescription, String discountType, Long fixedDiscountAmount,
    BigDecimal discountRate, Long maxDiscountAmount, long minimumOrderAmount,
    long discountAmount) {

  public static CouponDiscount from(CouponQuote quote) {
    DiscountPolicy policy = quote.discountPolicy();
    return new CouponDiscount(quote.couponUuid(), quote.userCouponUuid(), quote.couponName(),
        quote.couponDescription(), policy.discountType().name(), policy.fixedDiscountAmount(),
        policy.discountRate(), policy.maxDiscountAmount(), policy.minimumOrderAmount(),
        quote.discountAmount());
  }
}
