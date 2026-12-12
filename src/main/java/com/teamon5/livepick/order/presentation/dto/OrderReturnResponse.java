package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.domain.enums.PickupMethod;
import com.teamon5.livepick.order.domain.enums.ReturnReason;
import com.teamon5.livepick.order.domain.enums.ReturnStatus;
import com.teamon5.livepick.order.domain.model.OrderReturn;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.UUID;

public record OrderReturnResponse(
    UUID returnId,
    UUID orderId,
    UUID orderShopId,
    ReturnStatus status,
    ReturnReason reasonCode,
    boolean buyerFault,
    String reasonDetail,
    PickupMethod pickupMethod,
    String driverMessage,
    @Schema(description = "구매자 귀책 반품 배송비 기록. 환불액에서 빼지 않는다")
    long returnFee,
    String rejectReason,
    LocalDateTime requestedAt,
    @Schema(description = "판매자 승인·거절 시각")
    LocalDateTime decidedAt,
    @Schema(description = "환불 완료 시각")
    LocalDateTime completedAt) {

  public static OrderReturnResponse from(OrderReturn orderReturn) {
    return new OrderReturnResponse(orderReturn.getReturnUuid(), orderReturn.getOrderUuid(),
        orderReturn.getOrderShopUuid(), orderReturn.getStatus(), orderReturn.getReason(),
        orderReturn.isBuyerFault(), orderReturn.getReasonDetail(), orderReturn.getPickupMethod(),
        orderReturn.getDriverMessage(), orderReturn.getReturnFee(),
        orderReturn.getRejectReason(), orderReturn.getRequestedAt(), orderReturn.getDecidedAt(),
        orderReturn.getCompletedAt());
  }
}
