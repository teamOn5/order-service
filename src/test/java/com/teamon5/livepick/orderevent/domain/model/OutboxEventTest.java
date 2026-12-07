package com.teamon5.livepick.orderevent.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.orderevent.domain.enums.OutboxStatus;
import com.teamon5.livepick.orderevent.domain.exception.OrderEventErrorCode;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OutboxEventTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 10, 0);

  @Test
  void 이벤트는_발행_대기_상태로_저장되고_바로_발행할_수_있다() {
    OutboxEvent event = event();

    assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
    assertThat(event.getNextRetryAt()).isEqualTo(NOW);
  }

  @ParameterizedTest
  @CsvSource(value = {"' ', ORDER, order.events, {}", "OrderCreated, ORDER, order.events, ' '",
      "OrderCreated, ' ', order.events, {}", "OrderCreated, ORDER, ' ', {}"})
  void 필수_값이_비어_있으면_이벤트를_만들_수_없다(String eventType, String aggregateType,
      String topic, String payload) {
    assertThatThrownBy(() -> OutboxEvent.create(UUID.randomUUID(), eventType, aggregateType,
        UUID.randomUUID(), topic, payload, NOW))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OrderEventErrorCode.INVALID_OUTBOX_EVENT);
  }

  @Test
  void 발행하면_발행_시각을_남기고_재시도_대상에서_빠진다() {
    OutboxEvent event = event();

    event.markPublished(NOW.plusSeconds(1));

    assertThat(event.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
    assertThat(event.getPublishedAt()).isEqualTo(NOW.plusSeconds(1));
    assertThat(event.getNextRetryAt()).isNull();
  }

  @Test
  void 발행에_실패하면_지수_백오프로_다시_시도하고_열_번째에_포기한다() {
    OutboxEvent event = event();

    event.recordFailure("broker down", NOW);
    assertThat(event.getNextRetryAt()).isEqualTo(NOW.plusSeconds(10));
    for (int i = 1; i < 10; i++) {
      event.recordFailure("broker down", NOW);
    }

    assertThat(event.getStatus()).isEqualTo(OutboxStatus.FAILED);
    assertThat(event.getRetryCount()).isEqualTo(10);
    assertThat(event.getNextRetryAt()).isNull();
    assertThatThrownBy(() -> event.markPublished(NOW))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OrderEventErrorCode.INVALID_OUTBOX_STATUS_TRANSITION);
  }

  private OutboxEvent event() {
    return OutboxEvent.create(UUID.randomUUID(), "OrderCreated", "ORDER", UUID.randomUUID(),
        "order.events", "{\"eventId\":\"x\"}", NOW);
  }
}
