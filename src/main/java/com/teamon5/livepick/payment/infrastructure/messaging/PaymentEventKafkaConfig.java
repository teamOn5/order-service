package com.teamon5.livepick.payment.infrastructure.messaging;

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

// 같은 앱의 order 모듈 리스너와 설정을 나눠, 서비스를 분리할 때 그대로 옮길 수 있게 한다.
@Configuration
public class PaymentEventKafkaConfig {

  public static final String LISTENER_CONTAINER_FACTORY = "paymentEventListenerContainerFactory";
  static final String DLQ_SUFFIX = ".dlq";

  // 같은 주문의 결제가 동시에 저장돼 유니크 위반이 난 경우처럼 다시 하면 되는 실패를 위해
  // 1초 간격으로 3번 더 시도한다.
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
