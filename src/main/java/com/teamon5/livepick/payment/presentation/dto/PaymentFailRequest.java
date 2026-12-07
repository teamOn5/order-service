package com.teamon5.livepick.payment.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PaymentFailRequest(
    @Schema(description = "failUrl의 code", example = "PAY_PROCESS_CANCELED")
    @NotBlank @Size(max = 100)
    String code,

    @Schema(description = "failUrl의 message (선택)", example = "사용자에 의해 결제가 취소되었습니다.")
    @Size(max = 500)
    String message) {
}
