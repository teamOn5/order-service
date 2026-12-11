package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.Shipment;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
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
    @Schema(description = "택배사 코드, 발송 전이면 null", example = "CJ") String courierCompany,
    @Schema(description = "송장번호, 발송 전이면 null", example = "123456789012")
    String trackingNumber,
    @Schema(description = "발송 시각, 발송 전이면 null") LocalDateTime shippedAt,
    @Schema(description = "배송 완료 시각, 배송 완료 전이면 null") LocalDateTime deliveredAt,
    List<OrderItemResponse> items) {

  public static OrderShopResponse from(OrderShop shop) {
    Shipment shipment = shop.getShipment();
    return new OrderShopResponse(shop.getOrderShopUuid(), shop.getShopUuid(),
        shop.getShopName(), shop.getShopImageUrl(), shop.getProductAmount(),
        shop.getDiscountAmount(), shop.getDeliveryFee(), shop.getPaymentAmount(),
        shop.getDeliveryRequest(), shop.getDeliveryStatus(), shipment.courierCompany(),
        shipment.trackingNumber(), shipment.shippedAt(), shipment.deliveredAt(),
        shop.getItems().stream().map(OrderItemResponse::from).toList());
  }
}
