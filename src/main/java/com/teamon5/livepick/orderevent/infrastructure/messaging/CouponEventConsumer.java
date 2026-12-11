package com.teamon5.livepick.orderevent.infrastructure.messaging;

import com.msa.common.event.EventTopics;
import com.teamon5.livepick.orderevent.application.service.CouponEventService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CouponEventConsumer {

  private final CouponEventService couponEventService;

  @KafkaListener(topics = EventTopics.COUPON_EVENTS,
      containerFactory = OrderEventKafkaConfig.LISTENER_CONTAINER_FACTORY)
  public void consume(String message) {
    couponEventService.handle(message);
  }
}
