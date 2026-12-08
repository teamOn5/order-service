package com.teamon5.livepick.orderevent.application.dto;

import com.msa.common.event.AggregateType;
import com.msa.common.event.EventPayload;
import java.time.Instant;

// docs/order_event_contract.md 3-1. 환불에 실패한 취소 요청이다.
public record PaymentCancelFailedEvent(
    String paymentUuid,
    String orderUuid,
    String cancelRequestUuid,
    String failCode,
    String failMessage,
    Instant failedAt
) implements EventPayload {

  public static final String EVENT_TYPE = "PaymentCancelFailed";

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
