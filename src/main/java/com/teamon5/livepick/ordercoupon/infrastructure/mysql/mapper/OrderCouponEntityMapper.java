package com.teamon5.livepick.ordercoupon.infrastructure.mysql.mapper;

import com.teamon5.livepick.ordercoupon.domain.model.OrderCoupon;
import com.teamon5.livepick.ordercoupon.infrastructure.mysql.entity.OrderCouponEntity;

public final class OrderCouponEntityMapper {

  private OrderCouponEntityMapper() {
  }

  public static OrderCouponEntity toEntity(OrderCoupon coupon) {
    return new OrderCouponEntity(coupon.getId(), coupon.getOrderId(), coupon.getOrderShopId(),
        coupon.getCouponUuid(), coupon.getIssuedCouponUuid(), coupon.getIssuerType(),
        coupon.getCouponName(), coupon.getCouponDescription(), coupon.getDiscountType(),
        coupon.getDiscountValue(), coupon.getDiscountAmount(), coupon.getReservationStatus());
  }

  public static OrderCoupon toDomain(OrderCouponEntity entity) {
    return OrderCoupon.restore(entity.getId(), entity.getOrderId(), entity.getOrderShopId(),
        entity.getCouponUuid(), entity.getIssuedCouponUuid(), entity.getIssuerType(),
        entity.getCouponName(), entity.getCouponDescription(), entity.getDiscountType(),
        entity.getDiscountValue(), entity.getDiscountAmount(), entity.getReservationStatus());
  }
}
