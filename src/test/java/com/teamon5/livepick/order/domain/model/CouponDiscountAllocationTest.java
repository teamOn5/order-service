package com.teamon5.livepick.order.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class CouponDiscountAllocationTest {

  @Test
  void 상품_주문_금액_비율로_나누고_합은_할인액과_같다() {
    List<Long> shares = CouponDiscountAllocation.allocate(5_000L, List.of(49_000L, 12_000L));

    assertThat(shares).containsExactly(4_016L, 984L);
    assertThat(shares.stream().mapToLong(Long::longValue).sum()).isEqualTo(5_000L);
  }

  @Test
  void 버리고_남은_금액은_버린_몫이_큰_상품부터_1원씩_더한다() {
    assertThat(CouponDiscountAllocation.allocate(100L, List.of(1_000L, 1_000L, 1_000L)))
        .containsExactly(34L, 33L, 33L);
    assertThat(CouponDiscountAllocation.allocate(10L, List.of(100L, 200L)))
        .containsExactly(3L, 7L);
  }

  @Test
  void 어느_상품도_자기_주문_금액보다_많이_할인받지_않는다() {
    List<Long> lines = List.of(1L, 1L, 1L);

    List<Long> shares = CouponDiscountAllocation.allocate(2L, lines);

    assertThat(shares).containsExactly(1L, 1L, 0L);
  }

  @Test
  void 할인액이_없거나_금액이_0원인_상품은_할인하지_않는다() {
    assertThat(CouponDiscountAllocation.allocate(0L, List.of(10_000L, 5_000L)))
        .containsExactly(0L, 0L);
    assertThat(CouponDiscountAllocation.allocate(1_000L, List.of(0L, 5_000L)))
        .containsExactly(0L, 1_000L);
  }

  @Test
  void 큰_금액도_넘치지_않고_계산한다() {
    long big = Long.MAX_VALUE / 2;

    List<Long> shares = CouponDiscountAllocation.allocate(big, List.of(big, big));

    assertThat(shares.stream().mapToLong(Long::longValue).sum()).isEqualTo(big);
  }
}
