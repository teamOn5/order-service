package com.teamon5.livepick.orderevent.application.dto;

import com.msa.common.event.AggregateType;
import com.msa.common.event.EventPayload;
import java.time.Instant;

// docs/order_event_contract.md 3-1의 최소 필드다. payment 담당이 payload를 확정하면 맞춘다.
public record PaymentApprovedEvent(
    String paymentUuid,
    String orderUuid,
    long approvedAmount,
    String method,
    Instant approvedAt
) implements EventPayload {

  public static final String EVENT_TYPE = "PaymentApproved";

  @Override
  public String eventType() {
    return EVENT_TYPE;
  }

  @Override
  public AggregateType aggregateType() {
    return AggregateType.PAYMENT;
  }

  @Override
  public String aggregateUuid() {
    return paymentUuid;
  }
}
