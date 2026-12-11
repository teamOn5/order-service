package com.teamon5.livepick.ordercoupon.infrastructure.client.coupon;

import java.util.UUID;

public record CouponReserveRequest(UUID orderId, UUID userId, UUID shopId, long orderAmount) {
}
