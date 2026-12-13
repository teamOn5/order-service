package com.teamon5.livepick.ordercoupon.infrastructure.client.local;

import static com.teamon5.livepick.ordercoupon.infrastructure.client.local.LocalCouponClient.ACTIVE_SHOP;
import static com.teamon5.livepick.ordercoupon.infrastructure.client.local.LocalCouponClient.CLOSED_SHOP_FIXED;
import static com.teamon5.livepick.ordercoupon.infrastructure.client.local.LocalCouponClient.EXPIRED;
import static com.teamon5.livepick.ordercoupon.infrastructure.client.local.LocalCouponClient.FIXED_5000;
import static com.teamon5.livepick.ordercoupon.infrastructure.client.local.LocalCouponClient.PERCENT_12_5;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.ordercoupon.application.client.dto.CouponQuote;
import com.teamon5.livepick.ordercoupon.domain.enums.DiscountType;
import com.teamon5.livepick.ordercoupon.domain.exception.OrderCouponErrorCode;
import com.teamon5.livepick.support.ConcurrentRunner;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class LocalCouponClientTest {

  private static final UUID ACCOUNT = UUID.randomUUID();

  private final LocalCouponClient client = new LocalCouponClient();

  @Test
  void 예약하면서_쇼핑몰_쿠폰을_주문_금액에_적용한_할인액과_스냅샷을_돌려준다() {
    List<CouponQuote> quotes = client.reserve(UUID.randomUUID(), ACCOUNT, List.of(
        new CouponReservation(FIXED_5000, ACTIVE_SHOP, 30_000L),
        new CouponReservation(PERCENT_12_5, ACTIVE_SHOP, 100_000L)));
    CouponQuote fixed = quotes.get(0);
    CouponQuote percent = quotes.get(1);

    assertThat(fixed.userCouponUuid()).isEqualTo(FIXED_5000);
    assertThat(fixed.discountPolicy().discountType()).isEqualTo(DiscountType.FIXED);
    assertThat(fixed.discountAmount()).isEqualTo(5_000L);
    assertThat(percent.discountAmount()).isEqualTo(10_000L);
  }

  @Test
  void 없거나_만료됐거나_다른_쇼핑몰이거나_최소_주문금액_미만이면_쓸_수_없다() {
    assertNotApplicable(() -> reserve(UUID.randomUUID(), 50_000L));
    assertNotApplicable(() -> reserve(EXPIRED, 50_000L));
    assertNotApplicable(() -> reserve(CLOSED_SHOP_FIXED, 50_000L));
    assertNotApplicable(() -> reserve(FIXED_5000, 29_999L));
    assertThatNoException().isThrownBy(() -> reserve(FIXED_5000, 30_000L));
  }

  @Test
  void 하나라도_잡을_수_없으면_아무것도_잡지_않는다() {
    UUID holder = UUID.randomUUID();
    client.reserve(holder, ACCOUNT, coupons(PERCENT_12_5));

    assertErrorCode(() -> client.reserve(UUID.randomUUID(), ACCOUNT,
        coupons(FIXED_5000, PERCENT_12_5)), OrderCouponErrorCode.COUPON_ALREADY_RESERVED);
    assertNotApplicable(() -> client.reserve(UUID.randomUUID(), ACCOUNT,
        coupons(FIXED_5000, EXPIRED)));

    assertThatNoException().isThrownBy(() -> client.reserve(UUID.randomUUID(), ACCOUNT,
        coupons(FIXED_5000)));
  }

  @Test
  void 해제하면_다른_주문이_다시_잡을_수_있고_여러_번_해제해도_성공한다() {
    UUID first = UUID.randomUUID();
    client.reserve(first, ACCOUNT, coupons(FIXED_5000));

    client.release(first);
    client.release(first);
    client.release(UUID.randomUUID());

    assertThatNoException().isThrownBy(() -> client.reserve(UUID.randomUUID(), ACCOUNT,
        coupons(FIXED_5000)));
  }

  @Test
  void 같은_주문을_동시에_여러_번_예약해도_모두_성공한다() throws Exception {
    UUID order = UUID.randomUUID();
    List<Callable<Void>> requests = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      requests.add(() -> {
        client.reserve(order, ACCOUNT, coupons(FIXED_5000));
        return null;
      });
    }

    assertThat(ConcurrentRunner.run(requests)).containsOnlyNulls();
    assertErrorCode(() -> client.reserve(UUID.randomUUID(), ACCOUNT, coupons(FIXED_5000)),
        OrderCouponErrorCode.COUPON_ALREADY_RESERVED);
  }

  @Test
  void 여러_주문이_같은_쿠폰을_동시에_잡으면_한_주문만_성공한다() throws Exception {
    List<Callable<Void>> requests = new ArrayList<>();
    for (int i = 0; i < 20; i++) {
      requests.add(() -> {
        client.reserve(UUID.randomUUID(), ACCOUNT, coupons(FIXED_5000));
        return null;
      });
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).filteredOn(result -> result == null).hasSize(1);
    assertThat(results).filteredOn(result -> result != null).hasSize(19)
        .allSatisfy(result -> assertThat(result).isInstanceOf(BusinessException.class)
            .extracting("errorCode").isEqualTo(OrderCouponErrorCode.COUPON_ALREADY_RESERVED));
  }

  private List<CouponQuote> reserve(UUID userCouponUuid, long orderAmount) {
    return client.reserve(UUID.randomUUID(), ACCOUNT,
        List.of(new CouponReservation(userCouponUuid, ACTIVE_SHOP, orderAmount)));
  }

  private void assertNotApplicable(ThrowingCallable callable) {
    assertErrorCode(callable, OrderCouponErrorCode.COUPON_NOT_APPLICABLE);
  }

  private void assertErrorCode(ThrowingCallable callable, OrderCouponErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }

  private static List<CouponReservation> coupons(UUID... userCouponUuids) {
    return Arrays.stream(userCouponUuids)
        .map(uuid -> new CouponReservation(uuid, LocalCouponClient.ACTIVE_SHOP, 50_000L))
        .toList();
  }
}
