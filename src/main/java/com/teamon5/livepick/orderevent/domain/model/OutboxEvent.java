package com.teamon5.livepick.orderevent.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.orderevent.domain.enums.OutboxStatus;
import com.teamon5.livepick.orderevent.domain.exception.OrderEventErrorCode;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
public class OutboxEvent {

  private static final int MAX_EVENT_TYPE_LENGTH = 50;
  private static final int MAX_AGGREGATE_TYPE_LENGTH = 30;
  private static final int MAX_TOPIC_LENGTH = 100;
  private static final int MAX_ERROR_LENGTH = 1000;

  private Long id;
  private final UUID eventId;
  private final String eventType;
  private final String aggregateType;
  private final UUID aggregateUuid;
  private final String topic;
  private final String payload;
  private final LocalDateTime occurredAt;
  private OutboxStatus status;
  private int retryCount;
  private LocalDateTime nextRetryAt;
  private String lastError;
  private LocalDateTime publishedAt;

  private OutboxEvent(UUID eventId, String eventType, String aggregateType, UUID aggregateUuid,
      String topic, String payload, LocalDateTime occurredAt) {
    if (!isValidText(eventType, MAX_EVENT_TYPE_LENGTH)
        || !isValidText(aggregateType, MAX_AGGREGATE_TYPE_LENGTH)
        || !isValidText(topic, MAX_TOPIC_LENGTH)
        || payload == null || payload.isBlank()) {
      throw new BusinessException(OrderEventErrorCode.INVALID_OUTBOX_EVENT);
    }
    this.eventId = Objects.requireNonNull(eventId);
    this.eventType = eventType;
    this.aggregateType = aggregateType;
    this.aggregateUuid = Objects.requireNonNull(aggregateUuid);
    this.topic = topic;
    this.payload = payload;
    this.occurredAt = Objects.requireNonNull(occurredAt);
  }

  public static OutboxEvent create(UUID eventId, String eventType, String aggregateType,
      UUID aggregateUuid, String topic, String payload, LocalDateTime occurredAt) {
    OutboxEvent event = new OutboxEvent(eventId, eventType, aggregateType, aggregateUuid, topic,
        payload, occurredAt);
    event.status = OutboxStatus.PENDING;
    event.nextRetryAt = occurredAt;
    return event;
  }

  public static OutboxEvent restore(Long id, UUID eventId, String eventType,
      String aggregateType, UUID aggregateUuid, String topic, String payload,
      LocalDateTime occurredAt, OutboxStatus status, int retryCount, LocalDateTime nextRetryAt,
      String lastError, LocalDateTime publishedAt) {
    OutboxEvent event = new OutboxEvent(eventId, eventType, aggregateType, aggregateUuid, topic,
        payload, occurredAt);
    event.id = id;
    event.status = Objects.requireNonNull(status);
    event.retryCount = retryCount;
    event.nextRetryAt = nextRetryAt;
    event.lastError = lastError;
    event.publishedAt = publishedAt;
    return event;
  }

  public void markPublished(LocalDateTime now) {
    verifyPending();
    this.status = OutboxStatus.PUBLISHED;
    this.publishedAt = Objects.requireNonNull(now);
    this.nextRetryAt = null;
  }

  // 최대 횟수까지 실패하면 릴레이가 더 이상 잡지 않도록 FAILED로 남기고 운영자가 확인한다.
  public void recordFailure(String error, LocalDateTime now) {
    verifyPending();
    this.retryCount++;
    this.lastError = error == null || error.length() <= MAX_ERROR_LENGTH
        ? error : error.substring(0, MAX_ERROR_LENGTH);
    if (retryCount >= RetryBackoff.MAX_ATTEMPTS) {
      this.status = OutboxStatus.FAILED;
      this.nextRetryAt = null;
      return;
    }
    this.nextRetryAt = now.plus(RetryBackoff.delayAfter(retryCount));
  }

  private void verifyPending() {
    if (status != OutboxStatus.PENDING) {
      throw new BusinessException(OrderEventErrorCode.INVALID_OUTBOX_STATUS_TRANSITION);
    }
  }

  private static boolean isValidText(String value, int maxLength) {
    return value != null && !value.isBlank() && value.length() <= maxLength;
  }
}
