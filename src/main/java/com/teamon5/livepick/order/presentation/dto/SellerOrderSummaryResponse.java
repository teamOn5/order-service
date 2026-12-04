package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.SellerOrder;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record SellerOrderSummaryResponse(
    UUID orderShopId,
    UUID orderId,
    String orderNumber,
    OrderStatus orderStatus,
    DeliveryStatus deliveryStatus,
    LocalDateTime orderedAt,
    LocalDateTime paidAt,
    String receiverName,
    long productAmount,
    long discountAmount,
    long deliveryFee,
    long paymentAmount,
    List<OrderItemResponse> items) {

  public static SellerOrderSummaryResponse from(SellerOrder order) {
    OrderShop shop = order.shop();
    return new SellerOrderSummaryResponse(shop.getOrderShopUuid(), order.orderUuid(),
        order.orderNumber(), order.orderStatus(), shop.getDeliveryStatus(), order.orderedAt(),
        order.paidAt(), order.receiver().name(), shop.getProductAmount(),
        shop.getDiscountAmount(), shop.getDeliveryFee(), shop.getPaymentAmount(),
        shop.getItems().stream().map(OrderItemResponse::from).toList());
  }
}
