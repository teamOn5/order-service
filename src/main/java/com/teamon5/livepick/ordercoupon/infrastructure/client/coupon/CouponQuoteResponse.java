package com.teamon5.livepick.ordercoupon.infrastructure.client.coupon;

import com.teamon5.livepick.ordercoupon.application.client.dto.CouponQuote;
import com.teamon5.livepick.ordercoupon.domain.enums.DiscountType;
import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import java.math.BigDecimal;
import java.util.UUID;

// ApiResponse에서 data만 읽는다. coupon-service는 금액을 BigDecimal로 다룬다.
public record CouponQuoteResponse(Data data) {

  public record Data(UUID couponId, String couponName, String couponDescription,
      DiscountType discountType, BigDecimal fixedDiscountAmount, BigDecimal discountRate,
      BigDecimal maxDiscountAmount, BigDecimal minimumOrderAmount, BigDecimal discountAmount) {

    CouponQuote toQuote(UUID userCouponUuid) {
      DiscountPolicy policy = new DiscountPolicy(discountType, toWon(fixedDiscountAmount),
          discountRate, toWon(maxDiscountAmount), minimumOrderAmount.longValueExact());
      return new CouponQuote(couponId, userCouponUuid, couponName, couponDescription, policy,
          discountAmount.longValueExact());
    }

    private static Long toWon(BigDecimal amount) {
      return amount == null ? null : amount.longValueExact();
    }
  }
}
