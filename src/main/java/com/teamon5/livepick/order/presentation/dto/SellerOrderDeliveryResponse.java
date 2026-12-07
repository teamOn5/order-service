package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.Shipment;
import java.time.LocalDateTime;
import java.util.UUID;

public record SellerOrderDeliveryResponse(
    UUID orderShopId,
    DeliveryStatus deliveryStatus,
    String courierCompany,
    String trackingNumber,
    LocalDateTime shippedAt,
    LocalDateTime deliveredAt) {

  public static SellerOrderDeliveryResponse from(OrderShop shop) {
    Shipment shipment = shop.getShipment();
    return new SellerOrderDeliveryResponse(shop.getOrderShopUuid(), shop.getDeliveryStatus(),
        shipment.courierCompany(), shipment.trackingNumber(), shipment.shippedAt(),
        shipment.deliveredAt());
  }
}
