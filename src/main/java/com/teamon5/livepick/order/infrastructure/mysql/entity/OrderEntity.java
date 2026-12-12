package com.teamon5.livepick.order.infrastructure.mysql.entity;

import com.teamon5.livepick.order.domain.enums.CancelReason;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "order_uuid", nullable = false, unique = true, length = 36, updatable = false)
  private UUID orderUuid;

  @Column(name = "order_number", nullable = false, unique = true, length = 30, updatable = false)
  private String orderNumber;

  @Column(name = "account_uuid", nullable = false, length = 36, updatable = false)
  private UUID accountUuid;

  @Column(name = "idempotency_key", nullable = false, length = 100, updatable = false)
  private String idempotencyKey;

  @Enumerated(EnumType.STRING)
  @Column(name = "order_source", nullable = false, length = 20, updatable = false)
  private OrderSource orderSource;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 30)
  private OrderStatus status;

  @Enumerated(EnumType.STRING)
  @Column(name = "status_before_cancel", length = 30)
  private OrderStatus statusBeforeCancel;

  @Column(name = "cancel_request_uuid", length = 36)
  private UUID cancelRequestUuid;

  @Enumerated(EnumType.STRING)
  @Column(name = "cancel_reason", length = 30)
  private CancelReason cancelReason;

  @Column(name = "total_regular_amount", nullable = false)
  private long totalRegularAmount;

  @Column(name = "total_product_amount", nullable = false)
  private long totalProductAmount;

  @Column(name = "total_discount_amount", nullable = false)
  private long totalDiscountAmount;

  @Column(name = "total_delivery_fee", nullable = false)
  private long totalDeliveryFee;

  @Column(name = "final_payment_amount", nullable = false)
  private long finalPaymentAmount;

  @Column(name = "total_refunded_amount", nullable = false)
  private long totalRefundedAmount;

  @Column(name = "orderer_name", length = 50)
  private String ordererName;

  @Column(name = "receiver_name", nullable = false, length = 50)
  private String receiverName;

  @Column(name = "receiver_phone", nullable = false, length = 20)
  private String receiverPhone;

  @Column(name = "zip_code", nullable = false, length = 10)
  private String zipCode;

  @Column(name = "address", nullable = false)
  private String address;

  @Column(name = "address_detail")
  private String addressDetail;

  @Column(name = "address_alias", length = 20)
  private String addressAlias;

  @Column(name = "source_address_uuid", length = 36)
  private UUID sourceAddressUuid;

  @Column(name = "ordered_at", nullable = false, updatable = false)
  private LocalDateTime orderedAt;

  @Column(name = "paid_at")
  private LocalDateTime paidAt;

  @Column(name = "canceled_at")
  private LocalDateTime canceledAt;

  @Column(name = "completed_at")
  private LocalDateTime completedAt;

  @Version
  @Column(name = "version", nullable = false)
  private Long version;

  public OrderEntity(Long id, UUID orderUuid, String orderNumber, UUID accountUuid,
      String idempotencyKey, OrderSource orderSource, OrderStatus status,
      OrderStatus statusBeforeCancel, UUID cancelRequestUuid, CancelReason cancelReason,
      long totalRegularAmount, long totalProductAmount, long totalDiscountAmount,
      long totalDeliveryFee, long finalPaymentAmount, long totalRefundedAmount, String ordererName,
      String receiverName, String receiverPhone, String zipCode, String address,
      String addressDetail, String addressAlias, UUID sourceAddressUuid,
      LocalDateTime orderedAt, LocalDateTime paidAt, LocalDateTime canceledAt,
      LocalDateTime completedAt, Long version) {
    this.id = id;
    this.orderUuid = orderUuid;
    this.orderNumber = orderNumber;
    this.accountUuid = accountUuid;
    this.idempotencyKey = idempotencyKey;
    this.orderSource = orderSource;
    this.status = status;
    this.statusBeforeCancel = statusBeforeCancel;
    this.cancelRequestUuid = cancelRequestUuid;
    this.cancelReason = cancelReason;
    this.totalRegularAmount = totalRegularAmount;
    this.totalProductAmount = totalProductAmount;
    this.totalDiscountAmount = totalDiscountAmount;
    this.totalDeliveryFee = totalDeliveryFee;
    this.finalPaymentAmount = finalPaymentAmount;
    this.totalRefundedAmount = totalRefundedAmount;
    this.ordererName = ordererName;
    this.receiverName = receiverName;
    this.receiverPhone = receiverPhone;
    this.zipCode = zipCode;
    this.address = address;
    this.addressDetail = addressDetail;
    this.addressAlias = addressAlias;
    this.sourceAddressUuid = sourceAddressUuid;
    this.orderedAt = orderedAt;
    this.paidAt = paidAt;
    this.canceledAt = canceledAt;
    this.completedAt = completedAt;
    this.version = version;
  }
}
