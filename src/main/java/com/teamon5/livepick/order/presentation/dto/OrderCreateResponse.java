package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.Order;
import java.time.LocalDateTime;
import java.util.UUID;

public record OrderCreateResponse(
    UUID orderId,
    String orderNumber,
    OrderStatus status,
    long totalProductAmount,
    long totalDiscountAmount,
    long totalDeliveryFee,
    long finalPaymentAmount,
    LocalDateTime orderedAt) {

  public static OrderCreateResponse from(Order order) {
    return new OrderCreateResponse(order.getOrderUuid(), order.getOrderNumber(),
        order.getStatus(), order.getTotalProductAmount(), order.getTotalDiscountAmount(),
        order.getTotalDeliveryFee(), order.getFinalPaymentAmount(), order.getOrderedAt());
  }
}
