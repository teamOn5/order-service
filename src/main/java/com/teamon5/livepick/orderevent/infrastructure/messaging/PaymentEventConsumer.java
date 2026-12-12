package com.teamon5.livepick.orderevent.infrastructure.messaging;

import com.msa.common.event.EventTopics;
import com.teamon5.livepick.orderevent.application.service.PaymentEventService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PaymentEventConsumer {

  private final PaymentEventService paymentEventService;

  @KafkaListener(topics = EventTopics.PAYMENT_EVENTS,
      containerFactory = OrderEventKafkaConfig.LISTENER_CONTAINER_FACTORY)
  public void consume(String message) {
    paymentEventService.handle(message);
  }
}
