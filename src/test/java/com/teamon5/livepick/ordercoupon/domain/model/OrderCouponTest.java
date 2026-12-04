package com.teamon5.livepick.ordercoupon.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.ordercoupon.domain.enums.CouponIssuerType;
import com.teamon5.livepick.ordercoupon.domain.enums.CouponReservationStatus;
import com.teamon5.livepick.ordercoupon.domain.enums.DiscountType;
import com.teamon5.livepick.ordercoupon.domain.exception.OrderCouponErrorCode;
import java.util.UUID;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class OrderCouponTest {

  @Test
  void 쿠폰을_적용하면_예약_상태로_시작한다() {
    OrderCoupon coupon = coupon(DiscountType.PERCENT, 10L, 1_000L);

    assertThat(coupon.getReservationStatus()).isEqualTo(CouponReservationStatus.RESERVED);
    assertThat(coupon.getOrderShopId()).isEqualTo(2L);
  }

  @ParameterizedTest
  @MethodSource("invalidCoupons")
  void 쿠폰_스냅샷이나_할인_값이_규칙을_어기면_예외가_발생한다(String name, String description,
      DiscountType type, long value, long amount, OrderCouponErrorCode errorCode) {
    assertErrorCode(() -> OrderCoupon.create(1L, null, UUID.randomUUID(), UUID.randomUUID(),
        CouponIssuerType.PLATFORM, name, description, type, value, amount), errorCode);
  }

  @Test
  void 예약된_쿠폰은_결제_확정되거나_해제된다() {
    OrderCoupon confirmed = coupon(DiscountType.FIXED, 1_000L, 1_000L);
    OrderCoupon released = coupon(DiscountType.FIXED, 1_000L, 1_000L);

    confirmed.confirm();
    released.release();

    assertThat(confirmed.getReservationStatus()).isEqualTo(CouponReservationStatus.CONFIRMED);
    assertThat(released.getReservationStatus()).isEqualTo(CouponReservationStatus.RELEASED);
  }

  @Test
  void 확정된_쿠폰만_회원에게_되돌린다() {
    OrderCoupon confirmed = coupon(DiscountType.FIXED, 1_000L, 1_000L);
    OrderCoupon reserved = coupon(DiscountType.FIXED, 1_000L, 1_000L);
    confirmed.confirm();

    confirmed.restoreToUser();

    assertThat(confirmed.getReservationStatus()).isEqualTo(CouponReservationStatus.RESTORED);
    assertErrorCode(reserved::restoreToUser,
        OrderCouponErrorCode.INVALID_COUPON_RESERVATION_TRANSITION);
  }

  @Test
  void 해제되거나_확정된_쿠폰은_다시_확정하거나_해제할_수_없다() {
    OrderCoupon coupon = coupon(DiscountType.FIXED, 1_000L, 1_000L);
    coupon.release();

    assertErrorCode(coupon::confirm, OrderCouponErrorCode.INVALID_COUPON_RESERVATION_TRANSITION);
    assertErrorCode(coupon::release, OrderCouponErrorCode.INVALID_COUPON_RESERVATION_TRANSITION);
  }

  @Test
  void 저장된_값으로_쿠폰을_복원한다() {
    OrderCoupon coupon = OrderCoupon.restore(7L, 1L, null, UUID.randomUUID(), UUID.randomUUID(),
        CouponIssuerType.PLATFORM, "쿠폰", null, DiscountType.FIXED, 500L, 500L,
        CouponReservationStatus.CONFIRMED);

    assertThat(coupon.getId()).isEqualTo(7L);
    assertThat(coupon.getReservationStatus()).isEqualTo(CouponReservationStatus.CONFIRMED);
  }

  static Stream<Arguments> invalidCoupons() {
    return Stream.of(
        Arguments.of(" ", null, DiscountType.FIXED, 0L, 0L,
            OrderCouponErrorCode.INVALID_COUPON_SNAPSHOT),
        Arguments.of("가".repeat(101), null, DiscountType.FIXED, 0L, 0L,
            OrderCouponErrorCode.INVALID_COUPON_SNAPSHOT),
        Arguments.of("쿠폰", "가".repeat(501), DiscountType.FIXED, 0L, 0L,
            OrderCouponErrorCode.INVALID_COUPON_SNAPSHOT),
        Arguments.of("쿠폰", null, DiscountType.FIXED, -1L, 0L,
            OrderCouponErrorCode.INVALID_COUPON_DISCOUNT_VALUE),
        Arguments.of("쿠폰", null, DiscountType.FIXED, 0L, -1L,
            OrderCouponErrorCode.INVALID_COUPON_DISCOUNT_VALUE),
        Arguments.of("쿠폰", null, DiscountType.PERCENT, 101L, 0L,
            OrderCouponErrorCode.INVALID_COUPON_DISCOUNT_VALUE));
  }

  private OrderCoupon coupon(DiscountType type, long value, long amount) {
    return OrderCoupon.create(1L, 2L, UUID.randomUUID(), UUID.randomUUID(),
        CouponIssuerType.SELLER, "쇼핑몰 쿠폰", "설명", type, value, amount);
  }

  private void assertErrorCode(ThrowingCallable callable, OrderCouponErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
