package com.teamon5.livepick.orderevent.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import com.msa.common.event.EventJson;
import com.teamon5.livepick.orderevent.application.dto.OrderCreatedEvent;
import com.teamon5.livepick.orderevent.application.dto.OrderItemLine;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishService;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.application.service.OrderOutboxRelayService;
import com.teamon5.livepick.orderevent.application.service.OrderOutboxRelayServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// Outbox에 저장한 이벤트가 릴레이를 거쳐 Kafka에 주문 키와 원래 JSON으로 도착하는지 확인한다.
@EmbeddedKafka(partitions = 1, topics = "order.events")
@Import({OrderEventPublishServiceImpl.class, OrderOutboxRelayServiceImpl.class,
    OutboxEventRepositoryImpl.class, KafkaOrderEventSender.class,
    OrderOutboxKafkaRelayTest.KafkaConfig.class})
class OrderOutboxKafkaRelayTest extends MySqlIntegrationTest {

  private static final Duration POLL_TIMEOUT = Duration.ofSeconds(10);

  @Autowired
  private OrderEventPublishService publishService;

  @Autowired
  private OrderOutboxRelayService relayService;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private EmbeddedKafkaBroker broker;

  @Test
  void 저장한_OrderCreated가_주문_키로_order_events에_발행된다() {
    String orderUuid = UUID.randomUUID().toString();
    OrderCreatedEvent payload = new OrderCreatedEvent(orderUuid, "ORD20261204100000123456",
        UUID.randomUUID().toString(), "DIRECT", "머그", 10_000L, 0L, 3_000L, 13_000L,
        List.of(new OrderItemLine(UUID.randomUUID().toString(), UUID.randomUUID().toString(),
            UUID.randomUUID().toString(), null, 1, 10_000L, 10_000L, 0L, "PRODUCT_PAGE", null,
            null)),
        List.of(), Instant.now().truncatedTo(ChronoUnit.MICROS));
    new TransactionTemplate(transactionManager)
        .executeWithoutResult(status -> publishService.publish(payload));

    relayService.relayDue(LocalDateTime.now().plusSeconds(1), 1_000);

    ConsumerRecord<String, String> record = consume(orderUuid);
    assertThat(EventJson.readEventType(record.value())).isEqualTo("OrderCreated");
    assertThat(EventJson.fromJson(record.value(), OrderCreatedEvent.class).payload())
        .isEqualTo(payload);
  }

  // 다른 테스트가 남긴 건도 같은 토픽으로 갈 수 있어 이 주문 키의 레코드를 찾는다.
  private ConsumerRecord<String, String> consume(String key) {
    Map<String, Object> props = KafkaTestUtils.consumerProps(broker, "relay-test", false);
    props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    try (Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<>(props,
        new StringDeserializer(), new StringDeserializer()).createConsumer()) {
      broker.consumeFromAnEmbeddedTopic(consumer, "order.events");
      long deadline = System.nanoTime() + POLL_TIMEOUT.toNanos();
      while (System.nanoTime() < deadline) {
        for (ConsumerRecord<String, String> record
            : KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(1))) {
          if (key.equals(record.key())) {
            return record;
          }
        }
      }
    }
    throw new AssertionError("order.events 에서 key=" + key + " 레코드를 받지 못했습니다.");
  }

  @TestConfiguration
  static class KafkaConfig {

    @Bean
    KafkaTemplate<String, String> kafkaTemplate(EmbeddedKafkaBroker broker) {
      return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(
          KafkaTestUtils.producerProps(broker), new StringSerializer(), new StringSerializer()));
    }
  }
}
