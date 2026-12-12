package com.teamon5.livepick.orderevent.infrastructure.messaging;

import com.msa.common.event.EventTopics;
import com.teamon5.livepick.orderevent.application.service.AuthEventService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AuthEventConsumer {

  private final AuthEventService authEventService;

  @KafkaListener(topics = EventTopics.AUTH_EVENTS,
      containerFactory = OrderEventKafkaConfig.LISTENER_CONTAINER_FACTORY)
  public void consume(String message) {
    authEventService.handle(message);
  }
}
