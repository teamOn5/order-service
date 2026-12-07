package com.teamon5.livepick.order.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 구매자에게 취소 이유를 알려야 하므로 판매자 취소는 사유가 필수다.
public record SellerOrderCancelRequest(
    @Schema(description = "취소 사유 (필수, 최대 500자)", example = "재고 소진으로 발송이 어렵습니다.")
    @NotBlank
    @Size(max = 500)
    String reasonDetail) {

}
