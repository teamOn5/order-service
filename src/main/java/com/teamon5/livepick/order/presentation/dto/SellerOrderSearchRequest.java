package com.teamon5.livepick.order.presentation.dto;

import com.msa.common.core.page.PageConstants;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;

public record SellerOrderSearchRequest(
    @Schema(description = "주문 상태. CREATED 결제 전, PAID 결제 완료, CANCEL_REQUESTED 취소 요청 중(환불 대기),"
        + " PARTIALLY_CANCELED 부분 취소, CANCELED 취소 완료, COMPLETED 주문 완료. 비우면 전체")
    OrderStatus orderStatus,
    @Schema(description = "배송 상태. READY_FOR_SHIPPING 배송 준비 중, IN_DELIVERY 배송 중,"
        + " DELIVERED 배송 완료, RETURN_REQUESTED 반품 요청, RETURNED 반품 완료, CANCELED 취소."
        + " BEFORE_PAYMENT(결제 전)는 목록에 나오지 않는다. 비우면 전체")
    DeliveryStatus deliveryStatus,
    @Schema(description = "주문일 시작 (포함, yyyy-MM-dd). 비우면 제한 없음", example = "2026-12-01")
    @DateTimeFormat(iso = ISO.DATE) LocalDate from,
    @Schema(description = "주문일 끝 (포함, yyyy-MM-dd). 비우면 제한 없음", example = "2026-12-31")
    @DateTimeFormat(iso = ISO.DATE) LocalDate to,
    @Schema(description = "페이지 번호, 0부터 시작 (기본 0)", example = "0")
    @PositiveOrZero Integer page,
    @Schema(description = "페이지 크기, 1~100 (기본 20)", example = "20")
    @Positive @Max(PageConstants.MAX_SIZE) Integer size) {

  public int pageOrDefault() {
    return page == null ? PageConstants.DEFAULT_PAGE : page;
  }

  public int sizeOrDefault() {
    return size == null ? PageConstants.DEFAULT_SIZE : size;
  }
}
