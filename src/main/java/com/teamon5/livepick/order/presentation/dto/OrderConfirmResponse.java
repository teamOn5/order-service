package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.Order;
import java.time.LocalDateTime;
import java.util.UUID;

public record OrderConfirmResponse(
    UUID orderId,
    OrderStatus status,
    LocalDateTime completedAt) {

  public static OrderConfirmResponse from(Order order) {
    return new OrderConfirmResponse(order.getOrderUuid(), order.getStatus(),
        order.getCompletedAt());
  }
}
