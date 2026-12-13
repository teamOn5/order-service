package com.teamon5.livepick.payment.infrastructure.client.toss;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TossPaymentsConfigTest {

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = " ")
  void 시크릿_키가_없으면_기동하지_않는다(String secretKey) {
    assertThatThrownBy(() -> TossPaymentsConfig.builder("https://api.tosspayments.com",
        secretKey))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("TOSS_PAYMENTS_SECRET_KEY");
  }
}
