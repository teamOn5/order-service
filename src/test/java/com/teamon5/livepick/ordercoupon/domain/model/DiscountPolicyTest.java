package com.teamon5.livepick.ordercoupon.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.ordercoupon.domain.enums.DiscountType;
import com.teamon5.livepick.ordercoupon.domain.exception.OrderCouponErrorCode;
import java.math.BigDecimal;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class DiscountPolicyTest {

  @ParameterizedTest
  @CsvSource({
      "29999, 0",
      "30000, 5000"
  })
  void 정액_쿠폰은_최소_주문금액_이상일_때만_할인한다(long orderAmount, long expected) {
    DiscountPolicy policy = DiscountPolicy.fixed(5_000L, 30_000L);

    assertThat(policy.discountFor(orderAmount)).isEqualTo(expected);
  }

  @Test
  void 정액이_기준_금액보다_크면_기준_금액만큼만_할인한다() {
    DiscountPolicy policy = DiscountPolicy.fixed(5_000L, 0L);

    assertThat(policy.discountFor(4_000L)).isEqualTo(4_000L);
  }

  @ParameterizedTest
  @CsvSource({
      "10000, 1250",
      "10007, 1250",
      "100000, 10000"
  })
  void 정률_쿠폰은_1원_미만을_버리고_상한을_넘지_않는다(long orderAmount, long expected) {
    DiscountPolicy policy = DiscountPolicy.percent(new BigDecimal("12.5"), 10_000L, 0L);

    assertThat(policy.discountFor(orderAmount)).isEqualTo(expected);
  }

  @Test
  void 상한이_없는_정률_쿠폰은_100퍼센트면_기준_금액_전부를_할인한다() {
    DiscountPolicy policy = DiscountPolicy.percent(new BigDecimal("100"), null, 0L);

    assertThat(policy.discountFor(12_345L)).isEqualTo(12_345L);
    assertThat(policy.discountFor(0L)).isZero();
  }

  @Test
  void 정률은_소수_둘째_자리로_맞춰_저장한다() {
    DiscountPolicy policy = DiscountPolicy.percent(new BigDecimal("12.5"), null, 0L);

    assertThat(policy.discountRate()).isEqualTo(new BigDecimal("12.50"));
    assertThat(policy).isEqualTo(DiscountPolicy.percent(new BigDecimal("12.50"), null, 0L));
  }

  @ParameterizedTest
  @MethodSource("invalidPolicies")
  void 할인_유형에_맞지_않는_값이면_예외가_발생한다(DiscountType type, Long fixed, BigDecimal rate,
      Long max, long minimum) {
    assertThatThrownBy(() -> new DiscountPolicy(type, fixed, rate, max, minimum))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OrderCouponErrorCode.INVALID_COUPON_DISCOUNT_VALUE);
  }

  static Stream<Arguments> invalidPolicies() {
    BigDecimal rate = new BigDecimal("10");
    return Stream.of(
        Arguments.of(DiscountType.FIXED, null, null, null, 0L),
        Arguments.of(DiscountType.FIXED, 0L, null, null, 0L),
        Arguments.of(DiscountType.FIXED, 1_000L, rate, null, 0L),
        Arguments.of(DiscountType.FIXED, 1_000L, null, 5_000L, 0L),
        Arguments.of(DiscountType.FIXED, 1_000L, null, null, -1L),
        Arguments.of(DiscountType.PERCENT, null, null, null, 0L),
        Arguments.of(DiscountType.PERCENT, null, BigDecimal.ZERO, null, 0L),
        Arguments.of(DiscountType.PERCENT, null, new BigDecimal("100.01"), null, 0L),
        Arguments.of(DiscountType.PERCENT, null, new BigDecimal("12.345"), null, 0L),
        Arguments.of(DiscountType.PERCENT, 1_000L, rate, null, 0L),
        Arguments.of(DiscountType.PERCENT, null, rate, 0L, 0L));
  }
}
