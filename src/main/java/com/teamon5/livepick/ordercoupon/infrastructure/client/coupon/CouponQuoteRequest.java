package com.teamon5.livepick.ordercoupon.infrastructure.client.coupon;

import java.util.UUID;

public record CouponQuoteRequest(UUID userId, UUID shopId, long orderAmount) {
}
