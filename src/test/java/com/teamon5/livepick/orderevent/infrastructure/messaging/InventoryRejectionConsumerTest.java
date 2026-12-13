package com.teamon5.livepick.orderevent.infrastructure.messaging;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.teamon5.livepick.order.application.service.OrderCancelService;
import com.teamon5.livepick.orderevent.domain.repository.ProcessedEventRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class InventoryRejectionConsumerTest {

  @Test
  void requestsCancellationOnlyOnceForDuplicateRejection() {
    var processed = mock(ProcessedEventRepository.class);
    var cancellations = mock(OrderCancelService.class);
    var consumer = new InventoryRejectionConsumer(JsonMapper.builder().build(), processed,
        cancellations);
    UUID event = UUID.randomUUID();
    UUID order = UUID.randomUUID();
    var message = """
        {"eventId":"%s","type":"InventoryConfirmationRejected","orderId":"%s"}
        """.formatted(event, order);
    when(processed.markProcessed(event, "InventoryConfirmationRejected")).thenReturn(true, false);

    consumer.consume(message);
    consumer.consume(message);

    verify(cancellations).requestInventoryReleasedCancel(order);
    verifyNoMoreInteractions(cancellations);
  }
}
