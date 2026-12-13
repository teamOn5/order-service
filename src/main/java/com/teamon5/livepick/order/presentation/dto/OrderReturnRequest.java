package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.application.dto.OrderReturnCommand;
import com.teamon5.livepick.order.domain.enums.PickupMethod;
import com.teamon5.livepick.order.domain.enums.ReturnReason;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record OrderReturnRequest(
    @Schema(description = "반품할 쇼핑몰 주문 ID (주문 상세의 shops[].orderShopId)")
    @NotNull
    UUID orderShopId,
    @Schema(description = "반품 사유. CHANGE_OF_MIND·SIZE_COLOR는 구매자 귀책", example = "DEFECT_SELLER")
    @NotNull
    ReturnReason reasonCode,
    @Schema(description = "상세 사유 (선택)", example = "포장을 열어 보니 상품이 깨져 있어요.")
    @Size(max = 500)
    String reasonDetail,
    @Schema(description = "회수 방법", example = "COURIER_PICKUP")
    @NotNull
    PickupMethod pickupMethod,
    @Schema(description = "택배 기사 메시지 (선택)", example = "문 앞에 두었어요.")
    @Size(max = 100)
    String driverMessage) {

  public OrderReturnCommand toCommand() {
    return new OrderReturnCommand(orderShopId, reasonCode, reasonDetail, pickupMethod,
        driverMessage);
  }
}
