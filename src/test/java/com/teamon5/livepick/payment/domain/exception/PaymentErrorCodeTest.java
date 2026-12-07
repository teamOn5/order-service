package com.teamon5.livepick.payment.domain.exception;

import static org.assertj.core.api.Assertions.assertThatCode;

import com.msa.common.core.error.ErrorCodeValidator;
import org.junit.jupiter.api.Test;

class PaymentErrorCodeTest {

  @Test
  void 결제_에러_코드는_공통_형식과_상태값_규칙을_지킨다() {
    assertThatCode(() -> ErrorCodeValidator.validate(PaymentErrorCode.values()))
        .doesNotThrowAnyException();
  }
}
