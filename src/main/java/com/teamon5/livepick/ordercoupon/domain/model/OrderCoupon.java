package com.teamon5.livepick.ordercoupon.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.ordercoupon.domain.enums.CouponIssuerType;
import com.teamon5.livepick.ordercoupon.domain.enums.CouponReservationStatus;
import com.teamon5.livepick.ordercoupon.domain.enums.DiscountType;
import com.teamon5.livepick.ordercoupon.domain.exception.OrderCouponErrorCode;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
public class OrderCoupon {

  private static final int MAX_NAME_LENGTH = 100;
  private static final int MAX_DESCRIPTION_LENGTH = 500;
  private static final long MAX_PERCENT = 100L;

  private Long id;
  private final Long orderId;
  private final Long orderShopId;
  private final UUID couponUuid;
  private final UUID issuedCouponUuid;
  private final CouponIssuerType issuerType;
  private final String couponName;
  private final String couponDescription;
  private final DiscountType discountType;
  private final long discountValue;
  private final long discountAmount;
  private CouponReservationStatus reservationStatus;

  private OrderCoupon(Long orderId, Long orderShopId, UUID couponUuid, UUID issuedCouponUuid,
      CouponIssuerType issuerType, String couponName, String couponDescription,
      DiscountType discountType, long discountValue, long discountAmount) {
    validateSnapshot(couponName, couponDescription);
    validateDiscount(Objects.requireNonNull(discountType), discountValue, discountAmount);
    this.orderId = Objects.requireNonNull(orderId);
    this.orderShopId = orderShopId;
    this.couponUuid = Objects.requireNonNull(couponUuid);
    this.issuedCouponUuid = Objects.requireNonNull(issuedCouponUuid);
    this.issuerType = Objects.requireNonNull(issuerType);
    this.couponName = couponName;
    this.couponDescription = couponDescription;
    this.discountType = discountType;
    this.discountValue = discountValue;
    this.discountAmount = discountAmount;
  }

  public static OrderCoupon create(Long orderId, Long orderShopId, UUID couponUuid,
      UUID issuedCouponUuid, CouponIssuerType issuerType, String couponName,
      String couponDescription, DiscountType discountType, long discountValue,
      long discountAmount) {
    OrderCoupon coupon = new OrderCoupon(orderId, orderShopId, couponUuid, issuedCouponUuid,
        issuerType, couponName, couponDescription, discountType, discountValue, discountAmount);
    coupon.reservationStatus = CouponReservationStatus.RESERVED;
    return coupon;
  }

  public static OrderCoupon restore(Long id, Long orderId, Long orderShopId, UUID couponUuid,
      UUID issuedCouponUuid, CouponIssuerType issuerType, String couponName,
      String couponDescription, DiscountType discountType, long discountValue,
      long discountAmount, CouponReservationStatus reservationStatus) {
    OrderCoupon coupon = new OrderCoupon(orderId, orderShopId, couponUuid, issuedCouponUuid,
        issuerType, couponName, couponDescription, discountType, discountValue, discountAmount);
    coupon.id = id;
    coupon.reservationStatus = Objects.requireNonNull(reservationStatus);
    return coupon;
  }

  public void confirm() {
    changeReservation(CouponReservationStatus.RESERVED, CouponReservationStatus.CONFIRMED);
  }

  public void release() {
    changeReservation(CouponReservationStatus.RESERVED, CouponReservationStatus.RELEASED);
  }

  // 결제 확정 후 주문이 취소·환불되면 사용한 쿠폰을 회원에게 되돌린다.
  public void restoreToUser() {
    changeReservation(CouponReservationStatus.CONFIRMED, CouponReservationStatus.RESTORED);
  }

  private void changeReservation(CouponReservationStatus from, CouponReservationStatus to) {
    if (reservationStatus != from) {
      throw new BusinessException(OrderCouponErrorCode.INVALID_COUPON_RESERVATION_TRANSITION);
    }
    this.reservationStatus = to;
  }

  private static void validateSnapshot(String couponName, String couponDescription) {
    if (couponName == null || couponName.isBlank() || couponName.length() > MAX_NAME_LENGTH
        || (couponDescription != null && couponDescription.length() > MAX_DESCRIPTION_LENGTH)) {
      throw new BusinessException(OrderCouponErrorCode.INVALID_COUPON_SNAPSHOT);
    }
  }

  private static void validateDiscount(DiscountType discountType, long discountValue,
      long discountAmount) {
    if (discountValue < 0 || discountAmount < 0
        || (discountType == DiscountType.PERCENT && discountValue > MAX_PERCENT)) {
      throw new BusinessException(OrderCouponErrorCode.INVALID_COUPON_DISCOUNT_VALUE);
    }
  }
}
