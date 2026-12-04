package com.teamon5.livepick.orderevent.application.dto;

import com.msa.common.event.AggregateType;
import com.msa.common.event.EventPayload;
import java.time.Instant;
import java.util.List;

// common-event 1.4.0(common-module#21)의 OrderCreatedEvent와 필드가 같다.
// 1.4.0이 배포되면 이 record를 지우고 common-event 클래스로 바꾼다.
public record OrderCreatedEvent(
    String orderUuid,
    String orderNumber,
    String accountUuid,
    String orderSource,
    String orderName,
    long totalProductAmount,
    long totalDiscountAmount,
    long totalDeliveryFee,
    long finalPaymentAmount,
    List<OrderItemLine> items,
    List<AppliedCoupon> coupons,
    Instant orderedAt
) implements EventPayload {

  public static final String EVENT_TYPE = "OrderCreated";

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
