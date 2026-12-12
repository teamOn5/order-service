package com.teamon5.livepick.orderevent.application.dto;

import com.msa.common.event.order.OrderEvent;
import com.msa.common.event.order.OrderItemLine;
import java.time.Instant;
import java.util.List;

// common-event에 OrderCompletedEvent가 배포되기 전까지 같은 필드·eventType으로 먼저 발행한다.
// 배포 버전으로 올리면 이 record를 지우고 com.msa.common.event.order.OrderCompletedEvent를 쓴다.
public record OrderCompletedEvent(
    String orderUuid,
    String orderNumber,
    String accountUuid,
    String completedBy,
    List<OrderItemLine> items,
    Instant completedAt) implements OrderEvent {

  public static final String EVENT_TYPE = "OrderCompleted";

  @Override
  public String eventType() {
    return EVENT_TYPE;
  }
}
