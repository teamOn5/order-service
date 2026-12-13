package com.teamon5.livepick.ordercoupon.application.dto;

import java.util.UUID;

// orderAmount는 쿠폰을 적용하는 쇼핑몰의 상품 금액이다.
public record CouponReservation(UUID userCouponUuid, UUID shopUuid, long orderAmount) {
}
