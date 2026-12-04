package com.teamon5.livepick.order.application.dto;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.time.LocalDate;
import java.time.LocalDateTime;

// 날짜 조건(양 끝 포함)을 저장소 조회용 시각 범위 [from 0시, to 다음날 0시)로 바꾼다. null은 조건 없음이다.
public record OrderPeriod(LocalDateTime from, LocalDateTime to) {

  public static OrderPeriod of(LocalDate from, LocalDate to) {
    if (from != null && to != null && from.isAfter(to)) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDER_SEARCH_PERIOD);
    }
    return new OrderPeriod(from == null ? null : from.atStartOfDay(),
        to == null ? null : to.plusDays(1).atStartOfDay());
  }
}
