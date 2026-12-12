package com.teamon5.livepick.order.infrastructure.mysql.entity;

import com.teamon5.livepick.order.domain.enums.PickupMethod;
import com.teamon5.livepick.order.domain.enums.ReturnReason;
import com.teamon5.livepick.order.domain.enums.ReturnStatus;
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
@Table(name = "order_returns")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderReturnEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "return_uuid", nullable = false, unique = true, length = 36, updatable = false)
  private UUID returnUuid;

  @Column(name = "order_uuid", nullable = false, length = 36, updatable = false)
  private UUID orderUuid;

  @Column(name = "order_shop_uuid", nullable = false, length = 36, updatable = false)
  private UUID orderShopUuid;

  @Column(name = "shop_uuid", nullable = false, length = 36, updatable = false)
  private UUID shopUuid;

  @Column(name = "account_uuid", nullable = false, length = 36, updatable = false)
  private UUID accountUuid;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private ReturnStatus status;

  @Enumerated(EnumType.STRING)
  @Column(name = "reason_code", nullable = false, length = 30, updatable = false)
  private ReturnReason reason;

  @Column(name = "reason_detail", length = 500, updatable = false)
  private String reasonDetail;

  @Enumerated(EnumType.STRING)
  @Column(name = "pickup_method", nullable = false, length = 20, updatable = false)
  private PickupMethod pickupMethod;

  @Column(name = "driver_message", length = 100, updatable = false)
  private String driverMessage;

  @Column(name = "return_fee", nullable = false, updatable = false)
  private long returnFee;

  @Column(name = "reject_reason", length = 255)
  private String rejectReason;

  @Column(name = "requested_at", nullable = false, updatable = false)
  private LocalDateTime requestedAt;

  @Column(name = "decided_at")
  private LocalDateTime decidedAt;

  @Column(name = "completed_at")
  private LocalDateTime completedAt;

  public OrderReturnEntity(Long id, UUID returnUuid, UUID orderUuid, UUID orderShopUuid,
      UUID shopUuid, UUID accountUuid, ReturnStatus status, ReturnReason reason,
      String reasonDetail, PickupMethod pickupMethod, String driverMessage, long returnFee,
      String rejectReason, LocalDateTime requestedAt, LocalDateTime decidedAt,
      LocalDateTime completedAt) {
    this.id = id;
    this.returnUuid = returnUuid;
    this.orderUuid = orderUuid;
    this.orderShopUuid = orderShopUuid;
    this.shopUuid = shopUuid;
    this.accountUuid = accountUuid;
    this.status = status;
    this.reason = reason;
    this.reasonDetail = reasonDetail;
    this.pickupMethod = pickupMethod;
    this.driverMessage = driverMessage;
    this.returnFee = returnFee;
    this.rejectReason = rejectReason;
    this.requestedAt = requestedAt;
    this.decidedAt = decidedAt;
    this.completedAt = completedAt;
  }
}
