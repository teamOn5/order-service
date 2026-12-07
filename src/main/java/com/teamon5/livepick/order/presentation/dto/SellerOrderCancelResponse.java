package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.application.dto.OrderCancelResult;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import java.util.UUID;

// 취소는 아직 확정 전(CANCEL_REQUESTED)이다. 확정 여부는 쇼핑몰 주문 상세의 상태로 확인한다.
public record SellerOrderCancelResponse(
    UUID orderId,
    UUID orderShopId,
    OrderStatus status,
    UUID cancelRequestId,
    long refundAmount) {

  public static SellerOrderCancelResponse from(UUID orderShopId, OrderCancelResult result) {
    return new SellerOrderCancelResponse(result.order().getOrderUuid(), orderShopId,
        result.order().getStatus(), result.order().getCancelRequestUuid(), result.refundAmount());
  }
}
