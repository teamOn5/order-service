package com.teamon5.livepick.order.infrastructure.mysql.entity;

import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "order_shops")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderShopEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "order_shop_uuid", nullable = false, unique = true, length = 36,
      updatable = false)
  private UUID orderShopUuid;

  @Column(name = "order_id", nullable = false, updatable = false)
  private Long orderId;

  @Column(name = "shop_uuid", nullable = false, length = 36, updatable = false)
  private UUID shopUuid;

  @Column(name = "shop_name", nullable = false, length = 100, updatable = false)
  private String shopName;

  @Column(name = "shop_image_url", length = 1000, updatable = false)
  private String shopImageUrl;

  @Column(name = "regular_amount", nullable = false)
  private long regularAmount;

  @Column(name = "product_amount", nullable = false)
  private long productAmount;

  @Column(name = "discount_amount", nullable = false)
  private long discountAmount;

  @Column(name = "delivery_fee", nullable = false)
  private long deliveryFee;

  @Column(name = "payment_amount", nullable = false)
  private long paymentAmount;

  @Column(name = "delivery_policy_snapshot", updatable = false)
  private String deliveryPolicySnapshot;

  @Column(name = "delivery_request", updatable = false)
  private String deliveryRequest;

  @Enumerated(EnumType.STRING)
  @Column(name = "delivery_status", nullable = false, length = 30)
  private DeliveryStatus deliveryStatus;

  @Column(name = "courier_company", length = 50)
  private String courierCompany;

  @Column(name = "tracking_number", length = 100)
  private String trackingNumber;

  @Column(name = "shipped_at")
  private LocalDateTime shippedAt;

  @Column(name = "delivered_at")
  private LocalDateTime deliveredAt;

  // 판매자 주문 목록의 정렬·기간 기준이다. 주문 시각과 같은 값으로 넣어 orders와 어긋나지 않게 한다.
  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  public OrderShopEntity(Long id, UUID orderShopUuid, Long orderId, UUID shopUuid,
      String shopName, String shopImageUrl, long regularAmount, long productAmount,
      long discountAmount, long deliveryFee, long paymentAmount, String deliveryPolicySnapshot,
      String deliveryRequest, DeliveryStatus deliveryStatus, String courierCompany,
      String trackingNumber, LocalDateTime shippedAt, LocalDateTime deliveredAt,
      LocalDateTime createdAt) {
    this.id = id;
    this.orderShopUuid = orderShopUuid;
    this.orderId = orderId;
    this.shopUuid = shopUuid;
    this.shopName = shopName;
    this.shopImageUrl = shopImageUrl;
    this.regularAmount = regularAmount;
    this.productAmount = productAmount;
    this.discountAmount = discountAmount;
    this.deliveryFee = deliveryFee;
    this.paymentAmount = paymentAmount;
    this.deliveryPolicySnapshot = deliveryPolicySnapshot;
    this.deliveryRequest = deliveryRequest;
    this.deliveryStatus = deliveryStatus;
    this.courierCompany = courierCompany;
    this.trackingNumber = trackingNumber;
    this.shippedAt = shippedAt;
    this.deliveredAt = deliveredAt;
    this.createdAt = createdAt;
  }
}
