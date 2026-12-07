package com.teamon5.livepick.payment.application.dto;

import com.msa.common.event.AggregateType;
import com.msa.common.event.EventPayload;
import java.time.Instant;

// docs/payment_event_contract.md 2장. common-event에 payment 패키지가 배포되면 P-15에서 교체한다.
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
