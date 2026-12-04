package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.Order;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record OrderSummaryResponse(
    UUID orderId,
    String orderNumber,
    OrderStatus status,
    long finalPaymentAmount,
    LocalDateTime orderedAt,
    List<OrderShopResponse> shops) {

  public static OrderSummaryResponse from(Order order) {
    return new OrderSummaryResponse(order.getOrderUuid(), order.getOrderNumber(),
        order.getStatus(), order.getFinalPaymentAmount(), order.getOrderedAt(),
        order.getShops().stream().map(OrderShopResponse::from).toList());
  }
}
