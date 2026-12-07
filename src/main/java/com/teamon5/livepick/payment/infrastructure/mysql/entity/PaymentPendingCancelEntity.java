package com.teamon5.livepick.payment.infrastructure.mysql.entity;

import com.teamon5.livepick.payment.domain.enums.PaymentPendingCancelStatus;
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
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "payment_pending_cancels")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentPendingCancelEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "payment_id", nullable = false, updatable = false)
  private Long paymentId;

  @Column(name = "cancel_request_uuid", nullable = false, unique = true, length = 36,
      updatable = false)
  private UUID cancelRequestUuid;

  @Column(name = "cancel_type", nullable = false, length = 20, updatable = false)
  private String cancelType;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "order_item_uuids", nullable = false, updatable = false)
  private List<UUID> orderItemUuids;

  @Column(name = "refund_amount", nullable = false, updatable = false)
  private long refundAmount;

  @Column(name = "reason", length = 50, updatable = false)
  private String reason;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private PaymentPendingCancelStatus status;

  @Column(name = "processed_at")
  private LocalDateTime processedAt;

  @Version
  @Column(name = "version", nullable = false)
  private Long version;

  public PaymentPendingCancelEntity(Long id, Long paymentId, UUID cancelRequestUuid,
      String cancelType, List<UUID> orderItemUuids, long refundAmount, String reason,
      PaymentPendingCancelStatus status, LocalDateTime processedAt, Long version) {
    this.id = id;
    this.paymentId = paymentId;
    this.cancelRequestUuid = cancelRequestUuid;
    this.cancelType = cancelType;
    this.orderItemUuids = orderItemUuids;
    this.refundAmount = refundAmount;
    this.reason = reason;
    this.status = status;
    this.processedAt = processedAt;
    this.version = version;
  }
}
