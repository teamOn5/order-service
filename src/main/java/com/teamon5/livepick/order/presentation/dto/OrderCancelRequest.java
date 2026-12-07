package com.teamon5.livepick.order.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

public record OrderCancelRequest(
    @Schema(description = "취소 사유 직접 입력 (선택)", example = "단순 변심")
    @Size(max = 500)
    String reasonDetail) {

}
