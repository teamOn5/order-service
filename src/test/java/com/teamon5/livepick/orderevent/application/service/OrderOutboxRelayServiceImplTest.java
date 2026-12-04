package com.teamon5.livepick.orderevent.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.orderevent.application.client.OrderEventSender;
import com.teamon5.livepick.orderevent.domain.enums.OutboxStatus;
import com.teamon5.livepick.orderevent.domain.model.OutboxEvent;
import com.teamon5.livepick.orderevent.domain.repository.OutboxEventRepository;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// 다른 테스트가 남긴 건도 함께 처리될 수 있으므로 이 테스트가 만든 주문 키로만 확인한다.
@Import({OrderOutboxRelayServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderOutboxRelayServiceImplTest extends MySqlIntegrationTest {

  private static final int BATCH_SIZE = 1_000;

  @Autowired
  private OrderOutboxRelayService relayService;

  @Autowired
  private OutboxEventRepository repository;

  @MockitoBean
  private OrderEventSender sender;

  @Test
  void 보낼_때가_된_건을_주문_키로_저장된_JSON_그대로_보내고_발행_표시한다() {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    OutboxEvent event = save(UUID.randomUUID(), now.minusSeconds(1));

    relayService.relayDue(now, BATCH_SIZE);

    verify(sender).send("order.events", event.getAggregateUuid().toString(),
        event.getPayload());
    OutboxEvent found = repository.findByEventId(event.getEventId()).orElseThrow();
    assertThat(found.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
    assertThat(found.getPublishedAt()).isEqualTo(now);
    assertThat(found.getNextRetryAt()).isNull();
  }

  @Test
  void 다음_시도_시각이_아직이면_보내지_않는다() {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    OutboxEvent event = save(UUID.randomUUID(), now.plusSeconds(5));

    relayService.relayDue(now, BATCH_SIZE);

    verify(sender, never()).send(any(), eq(event.getAggregateUuid().toString()), any());
    assertThat(repository.findByEventId(event.getEventId()).orElseThrow().getStatus())
        .isEqualTo(OutboxStatus.PENDING);
  }

  @Test
  void 전송에_실패하면_실패를_기록하고_10초_뒤에_다시_보낸다() {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    OutboxEvent event = save(UUID.randomUUID(), now.minusSeconds(1));
    String key = event.getAggregateUuid().toString();
    doThrow(new IllegalStateException("broker down")).when(sender).send(any(), eq(key), any());

    relayService.relayDue(now, BATCH_SIZE);

    OutboxEvent failed = repository.findByEventId(event.getEventId()).orElseThrow();
    assertThat(failed.getStatus()).isEqualTo(OutboxStatus.PENDING);
    assertThat(failed.getRetryCount()).isEqualTo(1);
    assertThat(failed.getNextRetryAt()).isEqualTo(now.plusSeconds(10));
    assertThat(failed.getLastError()).isEqualTo("IllegalStateException: broker down");
  }

  @Test
  void 같은_주문의_앞선_건이_발행되기_전에는_뒤_건을_보내지_않는다() {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    UUID orderUuid = UUID.randomUUID();
    String key = orderUuid.toString();
    OutboxEvent first = save(orderUuid, now.minusSeconds(1));
    OutboxEvent second = save(orderUuid, now.minusSeconds(1));
    doThrow(new IllegalStateException("broker down"))
        .when(sender).send(any(), eq(key), eq(first.getPayload()));

    relayService.relayDue(now, BATCH_SIZE);
    relayService.relayDue(now.plusSeconds(10), BATCH_SIZE);

    verify(sender, never()).send(any(), eq(key), eq(second.getPayload()));
    assertThat(repository.findByEventId(second.getEventId()).orElseThrow().getStatus())
        .isEqualTo(OutboxStatus.PENDING);
  }

  @Test
  void 같은_주문의_건은_저장한_순서대로_보낸다() {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    UUID orderUuid = UUID.randomUUID();
    String key = orderUuid.toString();
    OutboxEvent first = save(orderUuid, now.minusSeconds(1));
    OutboxEvent second = save(orderUuid, now.minusSeconds(1));

    relayService.relayDue(now, BATCH_SIZE);
    relayService.relayDue(now, BATCH_SIZE);

    InOrder order = inOrder(sender);
    order.verify(sender).send("order.events", key, first.getPayload());
    order.verify(sender).send("order.events", key, second.getPayload());
  }

  private OutboxEvent save(UUID orderUuid, LocalDateTime nextRetryAt) {
    UUID eventId = UUID.randomUUID();
    return repository.save(OutboxEvent.create(eventId, "OrderCreated", "ORDER", orderUuid,
        "order.events", "{\"eventId\": \"" + eventId + "\"}", nextRetryAt));
  }
}
