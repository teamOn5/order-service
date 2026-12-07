package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// 택배사·송장번호는 발송(IN_DELIVERY)일 때만 쓰고 필수다. 배송 완료(DELIVERED)에서는 무시한다.
public record SellerOrderDeliveryRequest(
    @Schema(description = "바꿀 배송 상태", allowableValues = {"IN_DELIVERY", "DELIVERED"})
    @NotNull
    DeliveryStatus deliveryStatus,

    @Schema(description = "택배사 코드 (발송 시 필수)", example = "CJ")
    @Size(max = 50)
    String courierCompany,

    @Schema(description = "송장번호 (발송 시 필수)", example = "123456789012")
    @Size(max = 100)
    String trackingNumber) {

}
