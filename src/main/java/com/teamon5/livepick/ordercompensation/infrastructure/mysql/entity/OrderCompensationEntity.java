package com.teamon5.livepick.ordercompensation.infrastructure.mysql.entity;

import com.teamon5.livepick.ordercompensation.domain.enums.CompensationAction;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationStatus;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationTarget;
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
@Table(name = "order_compensations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderCompensationEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "compensation_uuid", nullable = false, unique = true, length = 36,
      updatable = false)
  private UUID compensationUuid;

  @Column(name = "order_uuid", nullable = false, length = 36, updatable = false)
  private UUID orderUuid;

  @Enumerated(EnumType.STRING)
  @Column(name = "target_service", nullable = false, length = 30, updatable = false)
  private CompensationTarget targetService;

  @Enumerated(EnumType.STRING)
  @Column(name = "action", nullable = false, length = 20, updatable = false)
  private CompensationAction action;

  @Column(name = "request_payload", nullable = false, updatable = false)
  private String requestPayload;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private CompensationStatus status;

  @Column(name = "retry_count", nullable = false)
  private int retryCount;

  @Column(name = "next_retry_at")
  private LocalDateTime nextRetryAt;

  @Column(name = "last_error", length = 1000)
  private String lastError;

  public OrderCompensationEntity(Long id, UUID compensationUuid, UUID orderUuid,
      CompensationTarget targetService, CompensationAction action, String requestPayload,
      CompensationStatus status, int retryCount, LocalDateTime nextRetryAt, String lastError) {
    this.id = id;
    this.compensationUuid = compensationUuid;
    this.orderUuid = orderUuid;
    this.targetService = targetService;
    this.action = action;
    this.requestPayload = requestPayload;
    this.status = status;
    this.retryCount = retryCount;
    this.nextRetryAt = nextRetryAt;
    this.lastError = lastError;
  }
}
