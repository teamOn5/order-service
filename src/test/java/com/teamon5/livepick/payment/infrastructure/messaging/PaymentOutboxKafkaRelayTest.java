package com.teamon5.livepick.payment.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import com.msa.common.event.EventJson;
import com.teamon5.livepick.payment.application.dto.PaymentApprovedEvent;
import com.teamon5.livepick.payment.application.service.PaymentEventPublishService;
import com.teamon5.livepick.payment.application.service.PaymentEventPublishServiceImpl;
import com.teamon5.livepick.payment.application.service.PaymentOutboxRelayService;
import com.teamon5.livepick.payment.application.service.PaymentOutboxRelayServiceImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentOutboxEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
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

// Outbox에 저장한 결제 이벤트가 릴레이를 거쳐 Kafka에 결제 키와 원래 JSON으로 도착하는지 확인한다.
@EmbeddedKafka(partitions = 1, topics = "payment.events")
@Import({PaymentEventPublishServiceImpl.class, PaymentOutboxRelayServiceImpl.class,
    PaymentOutboxEventRepositoryImpl.class, KafkaPaymentEventSender.class,
    PaymentOutboxKafkaRelayTest.KafkaConfig.class})
class PaymentOutboxKafkaRelayTest extends MySqlIntegrationTest {

  private static final Duration POLL_TIMEOUT = Duration.ofSeconds(10);

  @Autowired
  private PaymentEventPublishService publishService;

  @Autowired
  private PaymentOutboxRelayService relayService;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private EmbeddedKafkaBroker broker;

  @Test
  void 저장한_PaymentApproved가_결제_키로_payment_events에_발행된다() {
    String paymentUuid = UUID.randomUUID().toString();
    PaymentApprovedEvent payload = new PaymentApprovedEvent(paymentUuid,
        UUID.randomUUID().toString(), 58_000L, "카드",
        Instant.now().truncatedTo(ChronoUnit.MICROS));
    new TransactionTemplate(transactionManager)
        .executeWithoutResult(status -> publishService.publish(payload));

    relayService.relayDue(LocalDateTime.now().plusSeconds(1), 1_000);

    ConsumerRecord<String, String> record = consume(paymentUuid);
    assertThat(EventJson.readEventType(record.value())).isEqualTo("PaymentApproved");
    assertThat(EventJson.fromJson(record.value(), PaymentApprovedEvent.class).payload())
        .isEqualTo(payload);
  }

  // 다른 테스트가 남긴 건도 같은 토픽으로 갈 수 있어 이 결제 키의 레코드를 찾는다.
  private ConsumerRecord<String, String> consume(String key) {
    Map<String, Object> props = KafkaTestUtils.consumerProps(broker, "payment-relay-test", false);
    props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    try (Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<>(props,
        new StringDeserializer(), new StringDeserializer()).createConsumer()) {
      broker.consumeFromAnEmbeddedTopic(consumer, "payment.events");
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
    throw new AssertionError("payment.events 에서 key=" + key + " 레코드를 받지 못했습니다.");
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
