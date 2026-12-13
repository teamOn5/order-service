package com.teamon5.livepick.order.infrastructure.mysql.mapper;

import com.teamon5.livepick.order.domain.model.OrderReturn;
import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderReturnEntity;

public final class OrderReturnEntityMapper {

  private OrderReturnEntityMapper() {
  }

  public static OrderReturnEntity toEntity(OrderReturn orderReturn) {
    return new OrderReturnEntity(orderReturn.getId(), orderReturn.getReturnUuid(),
        orderReturn.getOrderUuid(), orderReturn.getOrderShopUuid(), orderReturn.getShopUuid(),
        orderReturn.getAccountUuid(), orderReturn.getStatus(), orderReturn.getReason(),
        orderReturn.getReasonDetail(), orderReturn.getPickupMethod(),
        orderReturn.getDriverMessage(), orderReturn.getReturnFee(),
        orderReturn.getRejectReason(), orderReturn.getRequestedAt(), orderReturn.getDecidedAt(),
        orderReturn.getCompletedAt());
  }

  public static OrderReturn toDomain(OrderReturnEntity entity) {
    return OrderReturn.restore(entity.getId(), entity.getReturnUuid(), entity.getOrderUuid(),
        entity.getOrderShopUuid(), entity.getShopUuid(), entity.getAccountUuid(),
        entity.getReason(), entity.getReasonDetail(), entity.getPickupMethod(),
        entity.getDriverMessage(), entity.getReturnFee(), entity.getStatus(),
        entity.getRejectReason(), entity.getRequestedAt(), entity.getDecidedAt(),
        entity.getCompletedAt());
  }
}
