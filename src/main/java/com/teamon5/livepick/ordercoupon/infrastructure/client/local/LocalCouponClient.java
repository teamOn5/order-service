package com.teamon5.livepick.ordercoupon.infrastructure.client.local;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.ordercoupon.application.client.CouponClient;
import com.teamon5.livepick.ordercoupon.application.client.dto.CouponQuote;
import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import com.teamon5.livepick.ordercoupon.domain.exception.OrderCouponErrorCode;
import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

// local 프로필에서 coupon-service 대신 쓰는 메모리 쿠폰이다. 예약하면서 할인액을 계산한다.
// 어떤 회원이든 같은 쿠폰을 가진 것으로 보고, 쿠폰 하나는 한 주문만 잡을 수 있다.
// 사용 중인지 확인하고 잡는 일이 한 번에 일어나야 하므로 두 메서드를 같은 락으로 묶는다.
@Component
@Profile("local")
public class LocalCouponClient implements CouponClient {

  // order 모듈 LocalShopClient의 쇼핑몰과 같은 값이다.
  public static final UUID ACTIVE_SHOP = UUID.fromString("22222222-2222-4222-8222-222222222222");
  public static final UUID CLOSED_SHOP = UUID.fromString("33333333-3333-4333-8333-333333333333");

  public static final UUID FIXED_5000 = UUID.fromString("cccccccc-0000-4000-8000-000000000001");
  public static final UUID PERCENT_12_5 = UUID.fromString("cccccccc-0000-4000-8000-000000000002");
  public static final UUID EXPIRED = UUID.fromString("cccccccc-0000-4000-8000-000000000003");
  public static final UUID CLOSED_SHOP_FIXED =
      UUID.fromString("cccccccc-0000-4000-8000-000000000004");

  private static final Map<UUID, LocalCoupon> COUPONS = Map.of(
      FIXED_5000, new LocalCoupon(UUID.fromString("dddddddd-0000-4000-8000-000000000001"),
          ACTIVE_SHOP, "5천원 할인", "3만원 이상 구매 시", DiscountPolicy.fixed(5_000L, 30_000L),
          false),
      PERCENT_12_5, new LocalCoupon(UUID.fromString("dddddddd-0000-4000-8000-000000000002"),
          ACTIVE_SHOP, "12.5% 할인", "최대 1만원",
          DiscountPolicy.percent(new BigDecimal("12.5"), 10_000L, 0L), false),
      EXPIRED, new LocalCoupon(UUID.fromString("dddddddd-0000-4000-8000-000000000003"),
          ACTIVE_SHOP, "만료 쿠폰", null, DiscountPolicy.fixed(1_000L, 0L), true),
      CLOSED_SHOP_FIXED, new LocalCoupon(UUID.fromString("dddddddd-0000-4000-8000-000000000004"),
          CLOSED_SHOP, "휴업 쇼핑몰 쿠폰", null, DiscountPolicy.fixed(1_000L, 0L), false));

  private final Map<UUID, UUID> reservedBy = new HashMap<>();
  private final Map<UUID, List<UUID>> reservations = new HashMap<>();

  @Override
  public synchronized List<CouponQuote> reserve(UUID orderUuid, UUID accountUuid,
      List<CouponReservation> coupons) {
    List<CouponQuote> quotes = coupons.stream().map(LocalCouponClient::quote).toList();
    if (reservations.containsKey(orderUuid)) {
      return quotes;
    }
    List<UUID> requested =
        coupons.stream().map(CouponReservation::userCouponUuid).distinct().toList();
    if (requested.stream().anyMatch(reservedBy::containsKey)) {
      throw new BusinessException(OrderCouponErrorCode.COUPON_ALREADY_RESERVED);
    }
    requested.forEach(userCouponUuid -> reservedBy.put(userCouponUuid, orderUuid));
    reservations.put(orderUuid, requested);
    return quotes;
  }

  private static CouponQuote quote(CouponReservation reservation) {
    LocalCoupon coupon = usableCoupon(reservation.userCouponUuid());
    long discountAmount = coupon.policy().discountFor(reservation.orderAmount());
    if (!coupon.shopUuid().equals(reservation.shopUuid()) || discountAmount == 0L) {
      throw new BusinessException(OrderCouponErrorCode.COUPON_NOT_APPLICABLE);
    }
    return new CouponQuote(coupon.couponUuid(), reservation.userCouponUuid(), coupon.name(),
        coupon.description(), coupon.policy(), discountAmount);
  }

  @Override
  public synchronized void release(UUID orderUuid) {
    List<UUID> userCouponUuids = reservations.remove(orderUuid);
    if (userCouponUuids != null) {
      userCouponUuids.forEach(reservedBy::remove);
    }
  }

  private static LocalCoupon usableCoupon(UUID userCouponUuid) {
    LocalCoupon coupon = COUPONS.get(userCouponUuid);
    if (coupon == null || coupon.expired()) {
      throw new BusinessException(OrderCouponErrorCode.COUPON_NOT_APPLICABLE);
    }
    return coupon;
  }

  private record LocalCoupon(UUID couponUuid, UUID shopUuid, String name, String description,
      DiscountPolicy policy, boolean expired) {
  }
}
