package com.teamon5.livepick.orderevent.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.EventErrorCode;
import com.teamon5.livepick.orderevent.application.service.PaymentEventService;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// 실제 브로커에서 payment.events 를 받아 처리 서비스에 넘기고, 형식 오류는 DLQ로 옮기는지 확인한다.
@SpringBootTest(classes = {PaymentEventConsumer.class, OrderEventKafkaConfig.class},
    properties = {
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.consumer.group-id=order-service",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "spring.kafka.listener.auto-startup=true"})
@ImportAutoConfiguration(KafkaAutoConfiguration.class)
@EmbeddedKafka(partitions = 1, topics = {"payment.events", "payment.events.dlq"})
class PaymentEventConsumerKafkaTest {

  private static final Duration WAIT = Duration.ofSeconds(20);

  @Autowired
  private KafkaTemplate<String, String> kafkaTemplate;

  @Autowired
  private EmbeddedKafkaBroker broker;

  @MockitoBean
  private PaymentEventService paymentEventService;

  @Test
  void payment_events_메시지를_받아_처리_서비스에_넘긴다() {
    String message = "{\"eventId\":\"" + UUID.randomUUID() + "\"}";

    kafkaTemplate.send("payment.events", UUID.randomUUID().toString(), message);

    verify(paymentEventService, timeout(WAIT.toMillis())).handle(message);
  }

  @Test
  void 다시_처리해도_같은_형식_오류는_재시도_없이_DLQ로_옮긴다() {
    String key = UUID.randomUUID().toString();
    String message = "{\"broken\":\"" + key + "\"}";
    doThrow(new BusinessException(EventErrorCode.EVENT_DESERIALIZE_FAILED))
        .when(paymentEventService).handle(message);

    kafkaTemplate.send("payment.events", key, message);

    ConsumerRecord<String, String> dead = consume("payment.events.dlq", key);
    assertThat(dead.value()).isEqualTo(message);
    verify(paymentEventService, times(1)).handle(message);
  }

  @Test
  void 일시적인_실패는_다시_처리한다() {
    String message = "{\"eventId\":\"" + UUID.randomUUID() + "\"}";
    doThrow(new IllegalStateException("낙관적 락 충돌")).doNothing()
        .when(paymentEventService).handle(message);

    kafkaTemplate.send("payment.events", UUID.randomUUID().toString(), message);

    verify(paymentEventService, timeout(WAIT.toMillis()).times(2)).handle(message);
  }

  private ConsumerRecord<String, String> consume(String topic, String key) {
    Map<String, Object> props = KafkaTestUtils.consumerProps(broker, "dlq-test", false);
    props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    try (Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<>(props,
        new StringDeserializer(), new StringDeserializer()).createConsumer()) {
      broker.consumeFromAnEmbeddedTopic(consumer, topic);
      long deadline = System.nanoTime() + WAIT.toNanos();
      while (System.nanoTime() < deadline) {
        for (ConsumerRecord<String, String> record
            : KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(1))) {
          if (key.equals(record.key())) {
            return record;
          }
        }
      }
    }
    throw new AssertionError(topic + " 에서 key=" + key + " 레코드를 받지 못했습니다.");
  }
}
