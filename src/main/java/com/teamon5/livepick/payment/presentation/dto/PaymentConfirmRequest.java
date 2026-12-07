package com.teamon5.livepick.payment.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// 금액은 successUrl로 받은 값을 그대로 받고, 결제 금액과 같은지는 서버가 확인한다.
public record PaymentConfirmRequest(
    @Schema(description = "successUrl의 paymentKey", example = "tgen_20261207100500abcd")
    @NotBlank @Size(max = 200)
    String paymentKey,

    @Schema(description = "successUrl의 amount", example = "58000")
    @NotNull
    Long amount) {
}
