package com.teamon5.livepick.order.application.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class OrderPeriodTest {

  @Test
  void 시작일_0시부터_종료일_다음날_0시_전까지로_바꾼다() {
    OrderPeriod period = OrderPeriod.of(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));

    assertThat(period.from()).isEqualTo(LocalDateTime.of(2026, 12, 1, 0, 0));
    assertThat(period.to()).isEqualTo(LocalDateTime.of(2027, 1, 1, 0, 0));
  }

  @Test
  void 하루만_지정하거나_한쪽만_지정할_수_있다() {
    LocalDate day = LocalDate.of(2026, 12, 4);

    assertThat(OrderPeriod.of(day, day))
        .isEqualTo(new OrderPeriod(day.atStartOfDay(), day.plusDays(1).atStartOfDay()));
    assertThat(OrderPeriod.of(day, null)).isEqualTo(new OrderPeriod(day.atStartOfDay(), null));
    assertThat(OrderPeriod.of(null, null)).isEqualTo(new OrderPeriod(null, null));
  }

  @Test
  void 시작일이_종료일보다_늦으면_거절한다() {
    assertThatThrownBy(() -> OrderPeriod.of(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 1)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OrderErrorCode.INVALID_ORDER_SEARCH_PERIOD);
  }
}
