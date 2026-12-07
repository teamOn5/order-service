package com.teamon5.livepick.orderevent.infrastructure.mysql.mapper;

import com.teamon5.livepick.orderevent.domain.model.OutboxEvent;
import com.teamon5.livepick.orderevent.infrastructure.mysql.entity.OutboxEventEntity;

public final class OutboxEventEntityMapper {

  private OutboxEventEntityMapper() {
  }

  public static OutboxEventEntity toEntity(OutboxEvent event) {
    return new OutboxEventEntity(event.getId(), event.getEventId(), event.getEventType(),
        event.getAggregateType(), event.getAggregateUuid(), event.getTopic(), event.getPayload(),
        event.getStatus(), event.getRetryCount(), event.getNextRetryAt(), event.getLastError(),
        event.getOccurredAt(), event.getPublishedAt());
  }

  public static OutboxEvent toDomain(OutboxEventEntity entity) {
    return OutboxEvent.restore(entity.getId(), entity.getEventId(), entity.getEventType(),
        entity.getAggregateType(), entity.getAggregateUuid(), entity.getTopic(),
        entity.getPayload(), entity.getOccurredAt(), entity.getStatus(), entity.getRetryCount(),
        entity.getNextRetryAt(), entity.getLastError(), entity.getPublishedAt());
  }
}
