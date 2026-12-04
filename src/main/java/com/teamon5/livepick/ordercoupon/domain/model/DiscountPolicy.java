package com.teamon5.livepick.ordercoupon.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.ordercoupon.domain.enums.DiscountType;
import com.teamon5.livepick.ordercoupon.domain.exception.OrderCouponErrorCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

// coupon-service 쿠폰의 할인 규칙 스냅샷이다.
// 정액은 fixedDiscountAmount만, 정률은 discountRate(소수 둘째 자리까지)와 선택 상한만 가진다.
public record DiscountPolicy(DiscountType discountType, Long fixedDiscountAmount,
    BigDecimal discountRate, Long maxDiscountAmount, long minimumOrderAmount) {

  private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
  private static final int MAX_RATE_SCALE = 2;

  public DiscountPolicy {
    Objects.requireNonNull(discountType);
    if (!isValid(discountType, fixedDiscountAmount, discountRate, maxDiscountAmount,
        minimumOrderAmount)) {
      throw new BusinessException(OrderCouponErrorCode.INVALID_COUPON_DISCOUNT_VALUE);
    }
    // DB DECIMAL(5,2)에서 읽은 값과 같게 비교되도록 소수 자릿수를 맞춘다.
    if (discountRate != null) {
      discountRate = discountRate.setScale(MAX_RATE_SCALE);
    }
  }

  public static DiscountPolicy fixed(long fixedDiscountAmount, long minimumOrderAmount) {
    return new DiscountPolicy(DiscountType.FIXED, fixedDiscountAmount, null, null,
        minimumOrderAmount);
  }

  public static DiscountPolicy percent(BigDecimal discountRate, Long maxDiscountAmount,
      long minimumOrderAmount) {
    return new DiscountPolicy(DiscountType.PERCENT, null, discountRate, maxDiscountAmount,
        minimumOrderAmount);
  }

  // coupon-service CouponSnapshot.discountFor와 같은 규칙이다.
  // 최소 주문금액 미만이면 0, 정률은 1원 미만을 버리고 상한을 적용하며, 할인액은 기준 금액을 넘지 않는다.
  public long discountFor(long orderAmount) {
    if (orderAmount <= 0 || orderAmount < minimumOrderAmount) {
      return 0L;
    }
    long discount = discountType == DiscountType.FIXED
        ? fixedDiscountAmount
        : percentDiscount(orderAmount);
    return Math.min(discount, orderAmount);
  }

  private long percentDiscount(long orderAmount) {
    long discount = BigDecimal.valueOf(orderAmount).multiply(discountRate)
        .divide(HUNDRED, 0, RoundingMode.DOWN).longValueExact();
    return maxDiscountAmount == null ? discount : Math.min(discount, maxDiscountAmount);
  }

  private static boolean isValid(DiscountType type, Long fixedDiscountAmount,
      BigDecimal discountRate, Long maxDiscountAmount, long minimumOrderAmount) {
    if (minimumOrderAmount < 0) {
      return false;
    }
    if (type == DiscountType.FIXED) {
      return fixedDiscountAmount != null && fixedDiscountAmount > 0
          && discountRate == null && maxDiscountAmount == null;
    }
    return fixedDiscountAmount == null && isValidRate(discountRate)
        && (maxDiscountAmount == null || maxDiscountAmount > 0);
  }

  private static boolean isValidRate(BigDecimal rate) {
    return rate != null && rate.signum() > 0 && rate.compareTo(HUNDRED) <= 0
        && rate.stripTrailingZeros().scale() <= MAX_RATE_SCALE;
  }
}
