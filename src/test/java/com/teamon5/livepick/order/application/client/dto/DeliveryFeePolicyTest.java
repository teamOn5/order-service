package com.teamon5.livepick.order.application.client.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DeliveryFeePolicyTest {

  @ParameterizedTest
  @CsvSource({
      "49999, 3000",
      "50000, 0"
  })
  void 상품_금액이_무료배송_기준_이상이면_배송비가_없다(long productAmount, long expected) {
    assertThat(new DeliveryFeePolicy(3_000L, 50_000L).feeFor(productAmount)).isEqualTo(expected);
  }

  @Test
  void 무료배송_기준이_없으면_항상_기본_배송비다() {
    assertThat(new DeliveryFeePolicy(2_500L, null).feeFor(1_000_000L)).isEqualTo(2_500L);
    assertThat(DeliveryFeePolicy.NONE.feeFor(1_000L)).isZero();
  }

  @Test
  void 배송비_정책을_JSON_스냅샷으로_남긴다() {
    assertThat(new DeliveryFeePolicy(3_000L, 50_000L).toSnapshot())
        .isEqualTo("{\"baseFee\":3000,\"freeShippingThreshold\":50000}");
    assertThat(new DeliveryFeePolicy(2_500L, null).toSnapshot())
        .isEqualTo("{\"baseFee\":2500,\"freeShippingThreshold\":null}");
  }
}
