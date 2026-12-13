package com.teamon5.livepick.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.payment.domain.enums.PaymentOutboxStatus;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PaymentOutboxEventTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 10, 0);

  @Test
  void 이벤트는_발행_대기_상태로_저장되고_바로_발행할_수_있다() {
    PaymentOutboxEvent event = event();

    assertThat(event.getStatus()).isEqualTo(PaymentOutboxStatus.PENDING);
    assertThat(event.getNextRetryAt()).isEqualTo(NOW);
  }

  @ParameterizedTest
  @CsvSource(value = {"' ', PAYMENT, payment.events, {}",
      "PaymentApproved, PAYMENT, payment.events, ' '",
      "PaymentApproved, ' ', payment.events, {}", "PaymentApproved, PAYMENT, ' ', {}"})
  void 필수_값이_비어_있으면_이벤트를_만들_수_없다(String eventType, String aggregateType,
      String topic, String payload) {
    assertThatThrownBy(() -> PaymentOutboxEvent.create(UUID.randomUUID(), eventType,
        aggregateType, UUID.randomUUID(), topic, payload, NOW))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.INVALID_OUTBOX_EVENT);
  }

  @Test
  void 이벤트_타입이_50자를_넘으면_이벤트를_만들_수_없다() {
    assertThatThrownBy(() -> PaymentOutboxEvent.create(UUID.randomUUID(), "e".repeat(51),
        "PAYMENT", UUID.randomUUID(), "payment.events", "{}", NOW))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.INVALID_OUTBOX_EVENT);
  }

  @Test
  void 발행하면_발행_시각을_남기고_재시도_대상에서_빠진다() {
    PaymentOutboxEvent event = event();

    event.markPublished(NOW.plusSeconds(1));

    assertThat(event.getStatus()).isEqualTo(PaymentOutboxStatus.PUBLISHED);
    assertThat(event.getPublishedAt()).isEqualTo(NOW.plusSeconds(1));
    assertThat(event.getNextRetryAt()).isNull();
  }

  @Test
  void 발행에_실패하면_10초부터_2배씩_늘려_다시_시도하고_10분을_넘기지_않는다() {
    PaymentOutboxEvent event = event();

    event.recordFailure("broker down", NOW);
    assertThat(event.getNextRetryAt()).isEqualTo(NOW.plusSeconds(10));
    event.recordFailure("broker down", NOW);
    assertThat(event.getNextRetryAt()).isEqualTo(NOW.plusSeconds(20));
    for (int i = 2; i < 9; i++) {
      event.recordFailure("broker down", NOW);
    }

    assertThat(event.getRetryCount()).isEqualTo(9);
    assertThat(event.getNextRetryAt()).isEqualTo(NOW.plusMinutes(10));
  }

  @Test
  void 열_번째_실패에서_포기하고_더_이상_발행할_수_없다() {
    PaymentOutboxEvent event = event();

    for (int i = 0; i < 10; i++) {
      event.recordFailure("broker down", NOW);
    }

    assertThat(event.getStatus()).isEqualTo(PaymentOutboxStatus.FAILED);
    assertThat(event.getNextRetryAt()).isNull();
    assertThatThrownBy(() -> event.markPublished(NOW))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.INVALID_OUTBOX_STATUS_TRANSITION);
  }

  @Test
  void 실패_사유는_1000자로_자른다() {
    PaymentOutboxEvent event = event();

    event.recordFailure("e".repeat(1_500), NOW);

    assertThat(event.getLastError()).hasSize(1_000);
  }

  private static PaymentOutboxEvent event() {
    return PaymentOutboxEvent.create(UUID.randomUUID(), "PaymentApproved", "PAYMENT",
        UUID.randomUUID(), "payment.events", "{\"eventId\":\"x\"}", NOW);
  }
}
