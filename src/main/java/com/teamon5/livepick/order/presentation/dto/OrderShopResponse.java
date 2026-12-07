package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.model.OrderShop;
import java.util.List;
import java.util.UUID;

public record OrderShopResponse(
    UUID orderShopId,
    UUID shopId,
    String shopName,
    String shopImageUrl,
    long productAmount,
    long discountAmount,
    long deliveryFee,
    long paymentAmount,
    String deliveryRequest,
    DeliveryStatus deliveryStatus,
    List<OrderItemResponse> items) {

  public static OrderShopResponse from(OrderShop shop) {
    return new OrderShopResponse(shop.getOrderShopUuid(), shop.getShopUuid(),
        shop.getShopName(), shop.getShopImageUrl(), shop.getProductAmount(),
        shop.getDiscountAmount(), shop.getDeliveryFee(), shop.getPaymentAmount(),
        shop.getDeliveryRequest(), shop.getDeliveryStatus(),
        shop.getItems().stream().map(OrderItemResponse::from).toList());
  }
}
