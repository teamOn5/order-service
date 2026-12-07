package com.teamon5.livepick.payment.infrastructure.mysql.entity;

import com.teamon5.livepick.payment.domain.enums.PaymentOutboxStatus;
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
@Table(name = "payment_outbox")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentOutboxEventEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "event_id", nullable = false, unique = true, length = 36, updatable = false)
  private UUID eventId;

  @Column(name = "event_type", nullable = false, length = 50, updatable = false)
  private String eventType;

  @Column(name = "aggregate_type", nullable = false, length = 30, updatable = false)
  private String aggregateType;

  @Column(name = "aggregate_uuid", nullable = false, length = 36, updatable = false)
  private UUID aggregateUuid;

  @Column(name = "topic", nullable = false, length = 100, updatable = false)
  private String topic;

  @Column(name = "payload", nullable = false, updatable = false)
  private String payload;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private PaymentOutboxStatus status;

  @Column(name = "retry_count", nullable = false)
  private int retryCount;

  @Column(name = "next_retry_at")
  private LocalDateTime nextRetryAt;

  @Column(name = "last_error", length = 1000)
  private String lastError;

  @Column(name = "occurred_at", nullable = false, updatable = false)
  private LocalDateTime occurredAt;

  @Column(name = "published_at")
  private LocalDateTime publishedAt;

  public PaymentOutboxEventEntity(Long id, UUID eventId, String eventType, String aggregateType,
      UUID aggregateUuid, String topic, String payload, PaymentOutboxStatus status,
      int retryCount, LocalDateTime nextRetryAt, String lastError, LocalDateTime occurredAt,
      LocalDateTime publishedAt) {
    this.id = id;
    this.eventId = eventId;
    this.eventType = eventType;
    this.aggregateType = aggregateType;
    this.aggregateUuid = aggregateUuid;
    this.topic = topic;
    this.payload = payload;
    this.status = status;
    this.retryCount = retryCount;
    this.nextRetryAt = nextRetryAt;
    this.lastError = lastError;
    this.occurredAt = occurredAt;
    this.publishedAt = publishedAt;
  }
}
