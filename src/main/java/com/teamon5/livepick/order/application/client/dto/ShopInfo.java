package com.teamon5.livepick.order.application.client.dto;

import java.util.UUID;

public record ShopInfo(UUID shopUuid, String shopName, String shopImageUrl, boolean orderable,
    DeliveryFeePolicy deliveryFeePolicy) {
}
