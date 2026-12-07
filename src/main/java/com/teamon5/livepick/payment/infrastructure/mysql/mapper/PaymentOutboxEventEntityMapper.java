package com.teamon5.livepick.payment.infrastructure.mysql.mapper;

import com.teamon5.livepick.payment.domain.model.PaymentOutboxEvent;
import com.teamon5.livepick.payment.infrastructure.mysql.entity.PaymentOutboxEventEntity;

public final class PaymentOutboxEventEntityMapper {

  private PaymentOutboxEventEntityMapper() {
  }

  public static PaymentOutboxEventEntity toEntity(PaymentOutboxEvent event) {
    return new PaymentOutboxEventEntity(event.getId(), event.getEventId(), event.getEventType(),
        event.getAggregateType(), event.getAggregateUuid(), event.getTopic(), event.getPayload(),
        event.getStatus(), event.getRetryCount(), event.getNextRetryAt(), event.getLastError(),
        event.getOccurredAt(), event.getPublishedAt());
  }

  public static PaymentOutboxEvent toDomain(PaymentOutboxEventEntity entity) {
    return PaymentOutboxEvent.restore(entity.getId(), entity.getEventId(), entity.getEventType(),
        entity.getAggregateType(), entity.getAggregateUuid(), entity.getTopic(),
        entity.getPayload(), entity.getOccurredAt(), entity.getStatus(), entity.getRetryCount(),
        entity.getNextRetryAt(), entity.getLastError(), entity.getPublishedAt());
  }
}
