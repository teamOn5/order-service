package com.teamon5.livepick.order.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class OrderNumbersTest {

  @Test
  void 주문번호는_ORD와_주문_시각과_난수_6자리로_만든다() {
    String orderNumber = OrderNumbers.next(LocalDateTime.of(2026, 12, 4, 9, 5, 7));

    assertThat(orderNumber).matches("ORD20261204090507\\d{6}").hasSize(23);
  }
}
