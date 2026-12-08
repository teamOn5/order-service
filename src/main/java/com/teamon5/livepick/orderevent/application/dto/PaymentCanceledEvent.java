package com.teamon5.livepick.orderevent.application.dto;

import com.msa.common.event.AggregateType;
import com.msa.common.event.EventPayload;
import java.time.Instant;
import java.util.List;

// docs/order_event_contract.md 3-1. 만료면 cancelRequestUuid가 null, orderItemUuids가 비어 있다.
public record PaymentCanceledEvent(
    String paymentUuid,
    String orderUuid,
    String cancelRequestUuid,
    String cancelType,
    List<String> orderItemUuids,
    long canceledAmount,
    String reason,
    Instant canceledAt
) implements EventPayload {

  public static final String EVENT_TYPE = "PaymentCanceled";
  public static final String REASON_EXPIRED = "EXPIRED";
  public static final String REASON_CANCEL_REQUESTED = "CANCEL_REQUESTED";
  public static final String CANCEL_TYPE_FULL = "FULL";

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
