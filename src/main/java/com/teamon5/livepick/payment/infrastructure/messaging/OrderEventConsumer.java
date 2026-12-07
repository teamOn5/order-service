package com.teamon5.livepick.payment.infrastructure.messaging;

import com.msa.common.event.EventTopics;
import com.teamon5.livepick.payment.application.service.OrderEventService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OrderEventConsumer {

  static final String GROUP_ID = "payment";

  private final OrderEventService orderEventService;

  @KafkaListener(topics = EventTopics.ORDER_EVENTS, groupId = GROUP_ID,
      containerFactory = PaymentEventKafkaConfig.LISTENER_CONTAINER_FACTORY)
  public void consume(String message) {
    orderEventService.handle(message);
  }
}
