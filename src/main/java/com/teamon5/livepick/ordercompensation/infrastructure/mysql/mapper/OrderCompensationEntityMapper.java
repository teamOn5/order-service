package com.teamon5.livepick.ordercompensation.infrastructure.mysql.mapper;

import com.teamon5.livepick.ordercompensation.domain.model.OrderCompensation;
import com.teamon5.livepick.ordercompensation.infrastructure.mysql.entity.OrderCompensationEntity;

public final class OrderCompensationEntityMapper {

  private OrderCompensationEntityMapper() {
  }

  public static OrderCompensationEntity toEntity(OrderCompensation compensation) {
    return new OrderCompensationEntity(compensation.getId(), compensation.getCompensationUuid(),
        compensation.getOrderUuid(), compensation.getTargetService(), compensation.getAction(),
        compensation.getRequestPayload(), compensation.getStatus(),
        compensation.getRetryCount(), compensation.getNextRetryAt(),
        compensation.getLastError());
  }

  public static OrderCompensation toDomain(OrderCompensationEntity entity) {
    return OrderCompensation.restore(entity.getId(), entity.getCompensationUuid(),
        entity.getOrderUuid(), entity.getTargetService(), entity.getAction(),
        entity.getRequestPayload(), entity.getStatus(), entity.getRetryCount(),
        entity.getNextRetryAt(), entity.getLastError());
  }
}
