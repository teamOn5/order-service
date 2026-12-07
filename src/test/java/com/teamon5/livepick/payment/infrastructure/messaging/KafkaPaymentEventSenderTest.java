package com.teamon5.livepick.payment.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

class KafkaPaymentEventSenderTest {

  @Test
  @SuppressWarnings("unchecked")
  void 브로커가_받지_못하면_외부_서비스_오류로_알린다() {
    KafkaTemplate<String, String> template = mock(KafkaTemplate.class);
    given(template.send("payment.events", "key", "{}")).willReturn(
        CompletableFuture.<SendResult<String, String>>failedFuture(
            new IllegalStateException("broker down")));

    assertThatThrownBy(
        () -> new KafkaPaymentEventSender(template).send("payment.events", "key", "{}"))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }
}
