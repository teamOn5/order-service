package com.teamon5.livepick.orderevent.infrastructure.messaging;

import com.teamon5.livepick.orderevent.application.service.PaymentEventService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PaymentEventConsumer {

  static final String PAYMENT_EVENTS_TOPIC = "payment.events";

  private final PaymentEventService paymentEventService;

  @KafkaListener(topics = PAYMENT_EVENTS_TOPIC,
      containerFactory = OrderEventKafkaConfig.LISTENER_CONTAINER_FACTORY)
  public void consume(String message) {
    paymentEventService.handle(message);
  }
}
