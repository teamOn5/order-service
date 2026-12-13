package com.teamon5.livepick.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.payment.application.client.PaymentEventSender;
import com.teamon5.livepick.payment.domain.enums.PaymentOutboxStatus;
import com.teamon5.livepick.payment.domain.model.PaymentOutboxEvent;
import com.teamon5.livepick.payment.domain.repository.PaymentOutboxEventRepository;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentOutboxEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// 다른 테스트가 남긴 건도 함께 처리될 수 있으므로 이 테스트가 만든 결제 키로만 확인한다.
@Import({PaymentOutboxRelayServiceImpl.class, PaymentOutboxEventRepositoryImpl.class})
class PaymentOutboxRelayServiceImplTest extends MySqlIntegrationTest {

  private static final int BATCH_SIZE = 1_000;

  @Autowired
  private PaymentOutboxRelayService relayService;

  @Autowired
  private PaymentOutboxEventRepository repository;

  @MockitoBean
  private PaymentEventSender sender;

  @Test
  void 보낼_때가_된_건을_결제_키로_저장된_JSON_그대로_보내고_발행_표시한다() {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    PaymentOutboxEvent event = save(UUID.randomUUID(), now.minusSeconds(1));

    relayService.relayDue(now, BATCH_SIZE);

    verify(sender).send("payment.events", event.getAggregateUuid().toString(),
        event.getPayload());
    PaymentOutboxEvent found = repository.findByEventId(event.getEventId()).orElseThrow();
    assertThat(found.getStatus()).isEqualTo(PaymentOutboxStatus.PUBLISHED);
    assertThat(found.getPublishedAt()).isEqualTo(now);
    assertThat(found.getNextRetryAt()).isNull();
  }

  @Test
  void 다음_시도_시각이_아직이면_보내지_않는다() {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    PaymentOutboxEvent event = save(UUID.randomUUID(), now.plusSeconds(5));

    relayService.relayDue(now, BATCH_SIZE);

    verify(sender, never()).send(any(), eq(event.getAggregateUuid().toString()), any());
    assertThat(repository.findByEventId(event.getEventId()).orElseThrow().getStatus())
        .isEqualTo(PaymentOutboxStatus.PENDING);
  }

  @Test
  void 전송에_실패하면_실패를_기록하고_10초_뒤에_다시_보낸다() {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    PaymentOutboxEvent event = save(UUID.randomUUID(), now.minusSeconds(1));
    String key = event.getAggregateUuid().toString();
    doThrow(new IllegalStateException("broker down")).when(sender).send(any(), eq(key), any());

    relayService.relayDue(now, BATCH_SIZE);

    PaymentOutboxEvent failed = repository.findByEventId(event.getEventId()).orElseThrow();
    assertThat(failed.getStatus()).isEqualTo(PaymentOutboxStatus.PENDING);
    assertThat(failed.getRetryCount()).isEqualTo(1);
    assertThat(failed.getNextRetryAt()).isEqualTo(now.plusSeconds(10));
    assertThat(failed.getLastError()).isEqualTo("IllegalStateException: broker down");
  }

  @Test
  void 같은_결제의_앞선_건이_발행되기_전에는_뒤_건을_보내지_않는다() {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    UUID paymentUuid = UUID.randomUUID();
    String key = paymentUuid.toString();
    PaymentOutboxEvent first = save(paymentUuid, now.minusSeconds(1));
    PaymentOutboxEvent second = save(paymentUuid, now.minusSeconds(1));
    doThrow(new IllegalStateException("broker down"))
        .when(sender).send(any(), eq(key), eq(first.getPayload()));

    relayService.relayDue(now, BATCH_SIZE);
    relayService.relayDue(now.plusSeconds(10), BATCH_SIZE);

    verify(sender, never()).send(any(), eq(key), eq(second.getPayload()));
    assertThat(repository.findByEventId(second.getEventId()).orElseThrow().getStatus())
        .isEqualTo(PaymentOutboxStatus.PENDING);
  }

  @Test
  void 같은_결제의_건은_저장한_순서대로_보낸다() {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    UUID paymentUuid = UUID.randomUUID();
    String key = paymentUuid.toString();
    PaymentOutboxEvent first = save(paymentUuid, now.minusSeconds(1));
    PaymentOutboxEvent second = save(paymentUuid, now.minusSeconds(1));

    relayService.relayDue(now, BATCH_SIZE);
    relayService.relayDue(now, BATCH_SIZE);

    InOrder order = inOrder(sender);
    order.verify(sender).send("payment.events", key, first.getPayload());
    order.verify(sender).send("payment.events", key, second.getPayload());
  }

  private PaymentOutboxEvent save(UUID paymentUuid, LocalDateTime nextRetryAt) {
    UUID eventId = UUID.randomUUID();
    return repository.save(PaymentOutboxEvent.create(eventId, "PaymentApproved", "PAYMENT",
        paymentUuid, "payment.events", "{\"eventId\": \"" + eventId + "\"}", nextRetryAt));
  }
}
