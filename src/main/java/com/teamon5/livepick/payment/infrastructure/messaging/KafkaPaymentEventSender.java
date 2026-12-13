package com.teamon5.livepick.payment.infrastructure.messaging;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.payment.application.client.PaymentEventSender;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class KafkaPaymentEventSender implements PaymentEventSender {

  // 릴레이 선점 임대(2분) 안에 끝나도록 브로커 응답은 10초까지만 기다린다.
  static final long SEND_TIMEOUT_SECONDS = 10;

  private final KafkaTemplate<String, String> kafkaTemplate;

  @Override
  public void send(String topic, String key, String payload) {
    try {
      kafkaTemplate.send(topic, key, payload).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw sendFailed(e);
    } catch (ExecutionException | TimeoutException e) {
      throw sendFailed(e);
    }
  }

  private static BusinessException sendFailed(Exception cause) {
    return new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR, cause);
  }
}
