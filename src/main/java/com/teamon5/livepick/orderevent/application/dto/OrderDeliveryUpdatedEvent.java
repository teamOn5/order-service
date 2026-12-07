package com.teamon5.livepick.orderevent.application.dto;

import com.msa.common.event.AggregateType;
import com.msa.common.event.EventPayload;
import java.time.Instant;
import java.util.List;

// common-event 1.4.0(common-module#21)의 OrderDeliveryUpdatedEvent와 필드가 같다.
// 1.4.0으로 올리면 이 record를 지우고 common-event 클래스로 바꾼다.
public record OrderDeliveryUpdatedEvent(
    String orderUuid,
    String orderShopUuid,
    String shopUuid,
    String accountUuid,
    String deliveryStatus,
    String courierCompany,
    String trackingNumber,
    List<String> orderItemUuids,
    Instant updatedAt
) implements EventPayload {

  public static final String EVENT_TYPE = "OrderDeliveryUpdated";

  @Override
  public String eventType() {
    return EVENT_TYPE;
  }

  @Override
  public AggregateType aggregateType() {
    return AggregateType.ORDER;
  }

  @Override
  public String aggregateUuid() {
    return orderUuid;
  }
}
