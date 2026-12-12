package com.teamon5.livepick.ordercoupon.application.client.dto;

import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import java.util.UUID;

// 쿠폰 예약 결과다. 주문 쿠폰 스냅샷으로 저장할 쿠폰 정보와 coupon-service가 계산한 할인액이다.
public record CouponQuote(UUID couponUuid, UUID userCouponUuid, String couponName,
    String couponDescription, DiscountPolicy discountPolicy, long discountAmount) {
}
