package com.teamon5.livepick.ordercoupon.infrastructure.mysql.mapper;

import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import com.teamon5.livepick.ordercoupon.domain.model.OrderCoupon;
import com.teamon5.livepick.ordercoupon.infrastructure.mysql.entity.OrderCouponEntity;

public final class OrderCouponEntityMapper {

  private OrderCouponEntityMapper() {
  }

  public static OrderCouponEntity toEntity(OrderCoupon coupon) {
    DiscountPolicy policy = coupon.getDiscountPolicy();
    return new OrderCouponEntity(coupon.getId(), coupon.getOrderId(), coupon.getOrderShopId(),
        coupon.getCouponUuid(), coupon.getIssuedCouponUuid(), coupon.getIssuerType(),
        coupon.getCouponName(), coupon.getCouponDescription(), policy.discountType(),
        policy.fixedDiscountAmount(), policy.discountRate(), policy.maxDiscountAmount(),
        policy.minimumOrderAmount(), coupon.getDiscountAmount(), coupon.getReservationStatus());
  }

  public static OrderCoupon toDomain(OrderCouponEntity entity) {
    DiscountPolicy policy = new DiscountPolicy(entity.getDiscountType(),
        entity.getFixedDiscountAmount(), entity.getDiscountRate(), entity.getMaxDiscountAmount(),
        entity.getMinimumOrderAmount());
    return OrderCoupon.restore(entity.getId(), entity.getOrderId(), entity.getOrderShopId(),
        entity.getCouponUuid(), entity.getIssuedCouponUuid(), entity.getIssuerType(),
        entity.getCouponName(), entity.getCouponDescription(), policy,
        entity.getDiscountAmount(), entity.getReservationStatus());
  }
}
