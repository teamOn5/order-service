package com.teamon5.livepick.ordercoupon.domain.exception;

import static org.assertj.core.api.Assertions.assertThatCode;

import com.msa.common.core.error.ErrorCodeValidator;
import org.junit.jupiter.api.Test;

class OrderCouponErrorCodeTest {

  @Test
  void 주문_쿠폰_에러_코드는_공통_형식과_상태값_규칙을_지킨다() {
    assertThatCode(() -> ErrorCodeValidator.validate(OrderCouponErrorCode.values()))
        .doesNotThrowAnyException();
  }
}
