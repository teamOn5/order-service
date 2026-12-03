package com.teamon5.livepick.ordercompensation.domain.exception;

import static org.assertj.core.api.Assertions.assertThatCode;

import com.msa.common.core.error.ErrorCodeValidator;
import org.junit.jupiter.api.Test;

class OrderCompensationErrorCodeTest {

  @Test
  void 보상_에러_코드는_공통_형식과_상태값_규칙을_지킨다() {
    assertThatCode(() -> ErrorCodeValidator.validate(OrderCompensationErrorCode.values()))
        .doesNotThrowAnyException();
  }
}
