package com.teamon5.livepick.orderevent.infrastructure.messaging;

import com.msa.common.core.error.BusinessException;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.kafka.autoconfigure.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

// 같은 앱의 payment 모듈 리스너에 영향을 주지 않도록 order 수신 전용 컨테이너 팩토리를 둔다.
@Configuration
public class OrderEventKafkaConfig {

  public static final String LISTENER_CONTAINER_FACTORY = "orderEventListenerContainerFactory";
  static final String DLQ_SUFFIX = ".dlq";

  // 낙관적 락 충돌처럼 잠깐 뒤 다시 하면 되는 실패를 위해 1초 간격으로 3번 더 시도한다.
  static final long RETRY_INTERVAL_MILLIS = 1_000L;
  static final long MAX_RETRIES = 3L;

  @Bean(LISTENER_CONTAINER_FACTORY)
  public ConcurrentKafkaListenerContainerFactory<Object, Object> listenerContainerFactory(
      ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
      ConsumerFactory<Object, Object> consumerFactory,
      KafkaTemplate<Object, Object> kafkaTemplate) {
    ConcurrentKafkaListenerContainerFactory<Object, Object> factory =
        new ConcurrentKafkaListenerContainerFactory<>();
    configurer.configure(factory, consumerFactory);
    factory.setCommonErrorHandler(errorHandler(kafkaTemplate));
    return factory;
  }

  // 재시도해도 결과가 같은 형식 오류(BusinessException)는 바로 DLQ로 보낸다.
  static DefaultErrorHandler errorHandler(KafkaTemplate<Object, Object> kafkaTemplate) {
    DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
        (record, exception) -> new TopicPartition(record.topic() + DLQ_SUFFIX, -1));
    DefaultErrorHandler handler = new DefaultErrorHandler(recoverer,
        new FixedBackOff(RETRY_INTERVAL_MILLIS, MAX_RETRIES));
    handler.addNotRetryableExceptions(BusinessException.class);
    return handler;
  }
}
