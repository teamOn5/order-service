package com.teamon5.livepick.payment.infrastructure.mysql.entity;

import com.teamon5.livepick.payment.domain.enums.PaymentTransactionStatus;
import com.teamon5.livepick.payment.domain.enums.PaymentTransactionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "payment_transactions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentTransactionEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "transaction_uuid", nullable = false, unique = true, length = 36,
      updatable = false)
  private UUID transactionUuid;

  @Column(name = "payment_id", nullable = false, updatable = false)
  private Long paymentId;

  @Column(name = "parent_transaction_id", updatable = false)
  private Long parentTransactionId;

  @Enumerated(EnumType.STRING)
  @Column(name = "transaction_type", nullable = false, length = 20, updatable = false)
  private PaymentTransactionType type;

  @Column(name = "requested_amount", nullable = false, updatable = false)
  private long requestedAmount;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private PaymentTransactionStatus status;

  @Column(name = "idempotency_key", nullable = false, length = 300, updatable = false)
  private String idempotencyKey;

  @Column(name = "pg_transaction_key", length = 64)
  private String pgTransactionKey;

  @Column(name = "cancel_request_uuid", unique = true, length = 36, updatable = false)
  private UUID cancelRequestUuid;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "order_item_uuids", updatable = false)
  private List<UUID> orderItemUuids;

  @Column(name = "cancel_reason", length = 255, updatable = false)
  private String cancelReason;

  @Column(name = "http_status")
  private Integer httpStatus;

  @Column(name = "fail_code", length = 100)
  private String failCode;

  @Column(name = "fail_message", length = 510)
  private String failMessage;

  @Column(name = "succeeded_at")
  private LocalDateTime succeededAt;

  @Column(name = "reconcile_count", nullable = false)
  private int reconcileCount;

  @Column(name = "next_reconcile_at")
  private LocalDateTime nextReconcileAt;

  public PaymentTransactionEntity(Long id, UUID transactionUuid, Long paymentId,
      Long parentTransactionId, PaymentTransactionType type, long requestedAmount,
      PaymentTransactionStatus status, String idempotencyKey, String pgTransactionKey,
      UUID cancelRequestUuid, List<UUID> orderItemUuids, String cancelReason,
      Integer httpStatus, String failCode, String failMessage, LocalDateTime succeededAt,
      int reconcileCount, LocalDateTime nextReconcileAt) {
    this.id = id;
    this.transactionUuid = transactionUuid;
    this.paymentId = paymentId;
    this.parentTransactionId = parentTransactionId;
    this.type = type;
    this.requestedAmount = requestedAmount;
    this.status = status;
    this.idempotencyKey = idempotencyKey;
    this.pgTransactionKey = pgTransactionKey;
    this.cancelRequestUuid = cancelRequestUuid;
    this.orderItemUuids = orderItemUuids;
    this.cancelReason = cancelReason;
    this.httpStatus = httpStatus;
    this.failCode = failCode;
    this.failMessage = failMessage;
    this.succeededAt = succeededAt;
    this.reconcileCount = reconcileCount;
    this.nextReconcileAt = nextReconcileAt;
  }
}
