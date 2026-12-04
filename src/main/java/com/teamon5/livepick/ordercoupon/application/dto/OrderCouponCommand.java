package com.teamon5.livepick.ordercoupon.application.dto;

// 저장된 쇼핑몰 주문 하나에 적용한 쿠폰이다.
public record OrderCouponCommand(Long orderShopId, CouponDiscount discount) {
}
