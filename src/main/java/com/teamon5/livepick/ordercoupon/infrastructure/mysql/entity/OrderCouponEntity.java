package com.teamon5.livepick.ordercoupon.infrastructure.mysql.entity;

import com.teamon5.livepick.ordercoupon.domain.enums.CouponIssuerType;
import com.teamon5.livepick.ordercoupon.domain.enums.CouponReservationStatus;
import com.teamon5.livepick.ordercoupon.domain.enums.DiscountType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "order_coupons")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderCouponEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "order_id", nullable = false, updatable = false)
  private Long orderId;

  @Column(name = "order_shop_id", updatable = false)
  private Long orderShopId;

  @Column(name = "coupon_uuid", nullable = false, length = 36, updatable = false)
  private UUID couponUuid;

  @Column(name = "issued_coupon_uuid", nullable = false, length = 36, updatable = false)
  private UUID issuedCouponUuid;

  @Enumerated(EnumType.STRING)
  @Column(name = "issuer_type", nullable = false, length = 20, updatable = false)
  private CouponIssuerType issuerType;

  @Column(name = "coupon_name", nullable = false, length = 100, updatable = false)
  private String couponName;

  @Column(name = "coupon_description", length = 500, updatable = false)
  private String couponDescription;

  @Enumerated(EnumType.STRING)
  @Column(name = "discount_type", nullable = false, length = 10, updatable = false)
  private DiscountType discountType;

  @Column(name = "discount_value", nullable = false, updatable = false)
  private long discountValue;

  @Column(name = "discount_amount", nullable = false, updatable = false)
  private long discountAmount;

  @Enumerated(EnumType.STRING)
  @Column(name = "reservation_status", nullable = false, length = 20)
  private CouponReservationStatus reservationStatus;

  public OrderCouponEntity(Long id, Long orderId, Long orderShopId, UUID couponUuid,
      UUID issuedCouponUuid, CouponIssuerType issuerType, String couponName,
      String couponDescription, DiscountType discountType, long discountValue,
      long discountAmount, CouponReservationStatus reservationStatus) {
    this.id = id;
    this.orderId = orderId;
    this.orderShopId = orderShopId;
    this.couponUuid = couponUuid;
    this.issuedCouponUuid = issuedCouponUuid;
    this.issuerType = issuerType;
    this.couponName = couponName;
    this.couponDescription = couponDescription;
    this.discountType = discountType;
    this.discountValue = discountValue;
    this.discountAmount = discountAmount;
    this.reservationStatus = reservationStatus;
  }
}
