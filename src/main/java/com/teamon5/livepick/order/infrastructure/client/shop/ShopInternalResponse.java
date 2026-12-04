package com.teamon5.livepick.order.infrastructure.client.shop;

// shopStatus: PENDING, ACTIVE, INACTIVE, SUSPENDED (shop-service ShopStatus)
public record ShopInternalResponse(String shopUuid, String shopName, String shopStatus) {
}
