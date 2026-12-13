package com.teamon5.livepick.payment.infrastructure.mysql.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "payment_processed_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentProcessedEventEntity {

  @Id
  @Column(name = "event_id", length = 36)
  private UUID eventId;

  @Column(name = "event_type", nullable = false, length = 50)
  private String eventType;

  @Column(name = "processed_at", nullable = false)
  private LocalDateTime processedAt;
}
