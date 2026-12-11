package com.teamon5.livepick.orderevent.infrastructure.messaging;

import com.teamon5.livepick.order.application.service.OrderCancelService;
import com.teamon5.livepick.orderevent.domain.repository.ProcessedEventRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class InventoryRejectionConsumer {

  private static final String REJECTED = "InventoryConfirmationRejected";

  private final JsonMapper json;
  private final ProcessedEventRepository processed;
  private final OrderCancelService cancellations;

  @Transactional
  @KafkaListener(topics = "${livepick.inventory.product-topic:product.events}",
      containerFactory = OrderEventKafkaConfig.LISTENER_CONTAINER_FACTORY)
  public void consume(String message) {
    var event = json.readTree(message);
    if (!REJECTED.equals(event.path("type").asString())) {
      return;
    }
    UUID eventId = UUID.fromString(event.required("eventId").asString());
    UUID orderId = UUID.fromString(event.required("orderId").asString());
    if (processed.markProcessed(eventId, REJECTED)) {
      cancellations.requestInventoryReleasedCancel(orderId);
    }
  }
}
