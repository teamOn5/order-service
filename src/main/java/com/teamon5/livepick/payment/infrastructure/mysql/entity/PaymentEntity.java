package com.teamon5.livepick.payment.infrastructure.mysql.entity;

import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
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
@Table(name = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "payment_uuid", nullable = false, unique = true, length = 36, updatable = false)
  private UUID paymentUuid;

  @Column(name = "order_uuid", nullable = false, unique = true, length = 36, updatable = false)
  private UUID orderUuid;

  @Column(name = "account_uuid", nullable = false, length = 36, updatable = false)
  private UUID accountUuid;

  @Column(name = "order_name", nullable = false, length = 100, updatable = false)
  private String orderName;

  @Column(name = "payment_key", unique = true, length = 200)
  private String paymentKey;

  @Column(name = "amount", nullable = false, updatable = false)
  private long amount;

  @Column(name = "canceled_amount", nullable = false)
  private long canceledAmount;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 30)
  private PaymentStatus status;

  @Column(name = "method", length = 50)
  private String method;

  @Column(name = "receipt_url", length = 2048)
  private String receiptUrl;

  @Column(name = "fail_code", length = 100)
  private String failCode;

  @Column(name = "fail_message", length = 510)
  private String failMessage;

  @Column(name = "expires_at", nullable = false, updatable = false)
  private LocalDateTime expiresAt;

  @Column(name = "approved_at")
  private LocalDateTime approvedAt;

  @Column(name = "canceled_at")
  private LocalDateTime canceledAt;

  @Version
  @Column(name = "version", nullable = false)
  private Long version;

  public PaymentEntity(Long id, UUID paymentUuid, UUID orderUuid, UUID accountUuid,
      String orderName, String paymentKey, long amount, long canceledAmount,
      PaymentStatus status, String method, String receiptUrl, String failCode,
      String failMessage, LocalDateTime expiresAt, LocalDateTime approvedAt,
      LocalDateTime canceledAt, Long version) {
    this.id = id;
    this.paymentUuid = paymentUuid;
    this.orderUuid = orderUuid;
    this.accountUuid = accountUuid;
    this.orderName = orderName;
    this.paymentKey = paymentKey;
    this.amount = amount;
    this.canceledAmount = canceledAmount;
    this.status = status;
    this.method = method;
    this.receiptUrl = receiptUrl;
    this.failCode = failCode;
    this.failMessage = failMessage;
    this.expiresAt = expiresAt;
    this.approvedAt = approvedAt;
    this.canceledAt = canceledAt;
    this.version = version;
  }
}
