package com.teamon5.livepick.payment.application.service;

import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventJson;
import com.msa.common.event.order.OrderCreatedEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

final class OrderCreatedFixture {

  static final Instant ORDERED_AT = Instant.parse("2026-12-07T01:00:00Z");
  static final long FINAL_AMOUNT = 58_000L;

  private OrderCreatedFixture() {
  }

  static OrderCreatedEvent orderCreated(String orderUuid, long finalPaymentAmount) {
    return new OrderCreatedEvent(orderUuid, "ORD20261207100000123456",
        UUID.randomUUID().toString(), "DIRECT", "머그 외 1건", 60_000L, 5_000L, 3_000L,
        finalPaymentAmount, List.of(), List.of(), ORDERED_AT);
  }

  // 호출할 때마다 eventId가 새로 생긴다.
  static String message(OrderCreatedEvent event) {
    return EventJson.toJson(EventEnvelope.of(event));
  }
}
