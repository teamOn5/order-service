package com.teamon5.livepick.order.application.dto;

import java.math.BigDecimal;
import java.util.UUID;

// orderShopUuid가 null이면 주문 전체에 적용한 쿠폰이다.
public record AppliedCoupon(UUID orderShopUuid, String couponName, String issuerType,
    String discountType, Long fixedDiscountAmount, BigDecimal discountRate,
    Long maxDiscountAmount, long minimumOrderAmount, long discountAmount) {
}
