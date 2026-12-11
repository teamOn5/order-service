package com.teamon5.livepick.ordercoupon.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.infrastructure.client.local.LocalCouponClient;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderCouponReservationServiceImplTest {

  private static final UUID ACCOUNT = UUID.randomUUID();

  private final OrderCouponReservationServiceImpl service =
      new OrderCouponReservationServiceImpl(new LocalCouponClient());

  @Test
  void 예약_결과를_다른_모듈에_넘길_값으로_바꾼다() {
    CouponDiscount discount = service.reserve(UUID.randomUUID(), ACCOUNT, List.of(
        new CouponReservation(LocalCouponClient.PERCENT_12_5, LocalCouponClient.ACTIVE_SHOP,
            40_000L))).get(0);

    assertThat(discount.userCouponUuid()).isEqualTo(LocalCouponClient.PERCENT_12_5);
    assertThat(discount.couponName()).isEqualTo("12.5% 할인");
    assertThat(discount.discountType()).isEqualTo("PERCENT");
    assertThat(discount.discountRate()).isEqualTo(new BigDecimal("12.50"));
    assertThat(discount.maxDiscountAmount()).isEqualTo(10_000L);
    assertThat(discount.fixedDiscountAmount()).isNull();
    assertThat(discount.discountAmount()).isEqualTo(5_000L);
  }

  @Test
  void 예약과_해제를_쿠폰_클라이언트에_맡긴다() {
    UUID order = UUID.randomUUID();
    service.reserve(order, ACCOUNT, coupons(LocalCouponClient.FIXED_5000));
    service.release(order);

    assertThatNoException().isThrownBy(() -> service.reserve(UUID.randomUUID(), ACCOUNT,
        coupons(LocalCouponClient.FIXED_5000)));
  }

  private static List<CouponReservation> coupons(UUID... userCouponUuids) {
    return Arrays.stream(userCouponUuids)
        .map(uuid -> new CouponReservation(uuid, LocalCouponClient.ACTIVE_SHOP, 50_000L))
        .toList();
  }
}
