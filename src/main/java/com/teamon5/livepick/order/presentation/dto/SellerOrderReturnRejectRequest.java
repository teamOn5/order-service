package com.teamon5.livepick.order.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 구매자에게 거절 이유를 알려야 하므로 사유가 필수다.
public record SellerOrderReturnRejectRequest(
    @Schema(description = "거절 사유 (필수, 최대 255자)", example = "사용 흔적이 있어 반품할 수 없습니다.")
    @NotBlank
    @Size(max = 255)
    String rejectReason) {

}
