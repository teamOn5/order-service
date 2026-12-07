package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.application.dto.OrderCancelResult;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import java.util.UUID;

// 취소는 아직 확정 전(CANCEL_REQUESTED)이다. 확정 여부는 주문 상세의 상태로 확인한다.
public record OrderCancelResponse(
    UUID orderId,
    OrderStatus status,
    UUID cancelRequestId,
    long refundAmount) {

  public static OrderCancelResponse from(OrderCancelResult result) {
    return new OrderCancelResponse(result.order().getOrderUuid(), result.order().getStatus(),
        result.order().getCancelRequestUuid(), result.refundAmount());
  }
}
