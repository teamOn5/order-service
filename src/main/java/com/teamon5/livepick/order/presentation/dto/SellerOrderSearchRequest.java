package com.teamon5.livepick.order.presentation.dto;

import com.msa.common.core.page.PageConstants;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;

public record SellerOrderSearchRequest(
    OrderStatus orderStatus,
    DeliveryStatus deliveryStatus,
    @DateTimeFormat(iso = ISO.DATE) LocalDate from,
    @DateTimeFormat(iso = ISO.DATE) LocalDate to,
    @PositiveOrZero Integer page,
    @Positive @Max(PageConstants.MAX_SIZE) Integer size) {

  public int pageOrDefault() {
    return page == null ? PageConstants.DEFAULT_PAGE : page;
  }

  public int sizeOrDefault() {
    return size == null ? PageConstants.DEFAULT_SIZE : size;
  }
}
