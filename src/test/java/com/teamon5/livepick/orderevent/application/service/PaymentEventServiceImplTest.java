package com.teamon5.livepick.orderevent.application.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventErrorCode;
import com.msa.common.event.EventJson;
import com.msa.common.event.EventPayload;
import com.msa.common.event.order.OrderPaidEvent;
import com.teamon5.livepick.order.application.service.OrderPaymentService;
import com.teamon5.livepick.orderevent.application.dto.PaymentApprovedEvent;
import com.teamon5.livepick.orderevent.application.dto.PaymentCancelFailedEvent;
import com.teamon5.livepick.orderevent.application.dto.PaymentCanceledEvent;
import com.teamon5.livepick.orderevent.application.dto.PaymentFailedEvent;
import com.teamon5.livepick.orderevent.domain.repository.ProcessedEventRepository;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentEventServiceImplTest {

  private static final Instant AT = Instant.parse("2026-12-04T01:00:00Z");
  private static final UUID ORDER_UUID = UUID.randomUUID();
  private static final UUID PAYMENT_UUID = UUID.randomUUID();
  private static final LocalDateTime LOCAL_AT = LocalDateTime.ofInstant(AT, ZoneId.systemDefault());

  @Mock
  private ProcessedEventRepository processedEventRepository;

  @Mock
  private OrderPaymentService orderPaymentService;

  @InjectMocks
  private PaymentEventServiceImpl paymentEventService;

  @Test
  void 결제_승인은_처리_기록을_남기고_주문에_반영한다() {
    EventEnvelope<PaymentApprovedEvent> envelope = EventEnvelope.of(new PaymentApprovedEvent(
        PAYMENT_UUID.toString(), ORDER_UUID.toString(), 13_000L, "CARD", AT));
    given(processedEventRepository.markProcessed(UUID.fromString(envelope.eventId()),
        "PaymentApproved")).willReturn(true);

    paymentEventService.handle(EventJson.toJson(envelope));

    verify(orderPaymentService).approve(ORDER_UUID, PAYMENT_UUID, 13_000L,
        LocalDateTime.ofInstant(AT, ZoneId.systemDefault()));
  }

  @Test
  void 결제_실패는_주문_취소로_반영한다() {
    EventEnvelope<PaymentFailedEvent> envelope = EventEnvelope.of(new PaymentFailedEvent(
        PAYMENT_UUID.toString(), ORDER_UUID.toString(), "REJECT_CARD", "한도 초과", AT));
    given(processedEventRepository.markProcessed(any(), eq("PaymentFailed"))).willReturn(true);

    paymentEventService.handle(EventJson.toJson(envelope));

    verify(orderPaymentService).fail(ORDER_UUID,
        LocalDateTime.ofInstant(AT, ZoneId.systemDefault()));
  }

  @Test
  void 결제_만료는_주문_만료_취소로_반영한다() {
    handle(new PaymentCanceledEvent(PAYMENT_UUID.toString(), ORDER_UUID.toString(), null,
        "FULL", List.of(), 0L, "EXPIRED", AT));

    verify(orderPaymentService).expire(ORDER_UUID, LOCAL_AT);
  }

  @Test
  void 취소_요청의_전체_취소는_환불액과_함께_취소_확정으로_반영한다() {
    UUID cancelRequestUuid = UUID.randomUUID();
    handle(new PaymentCanceledEvent(PAYMENT_UUID.toString(), ORDER_UUID.toString(),
        cancelRequestUuid.toString(), "FULL", List.of(), 13_000L, "CANCEL_REQUESTED", AT));

    verify(orderPaymentService).confirmCancel(ORDER_UUID, cancelRequestUuid, 13_000L, LOCAL_AT);
  }

  @Test
  void 부분_취소나_알_수_없는_사유의_결제_취소는_주문에_반영하지_않는다() {
    handle(new PaymentCanceledEvent(PAYMENT_UUID.toString(), ORDER_UUID.toString(),
        UUID.randomUUID().toString(), "PARTIAL", List.of(), 1_000L, "CANCEL_REQUESTED", AT));
    handle(new PaymentCanceledEvent(PAYMENT_UUID.toString(), ORDER_UUID.toString(),
        UUID.randomUUID().toString(), "FULL", List.of(), 0L, "UNKNOWN", AT));

    verifyNoInteractions(orderPaymentService);
  }

  @Test
  void 취소_요청_UUID가_없는_취소_확정은_형식_오류로_알린다() {
    String message = EventJson.toJson(EventEnvelope.of(new PaymentCanceledEvent(
        PAYMENT_UUID.toString(), ORDER_UUID.toString(), null, "FULL", List.of(), 0L,
        "CANCEL_REQUESTED", AT)));
    given(processedEventRepository.markProcessed(any(), any())).willReturn(true);

    assertThatThrownBy(() -> paymentEventService.handle(message))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(EventErrorCode.EVENT_DESERIALIZE_FAILED);
  }

  @Test
  void 환불_실패는_취소_요청_되돌리기로_반영한다() {
    UUID cancelRequestUuid = UUID.randomUUID();
    handle(new PaymentCancelFailedEvent(PAYMENT_UUID.toString(), ORDER_UUID.toString(),
        cancelRequestUuid.toString(), "PG_ERROR", "환불 실패", AT));

    verify(orderPaymentService).revertCancel(ORDER_UUID, cancelRequestUuid);
  }

  @Test
  void 이미_처리한_이벤트는_주문에_다시_반영하지_않는다() {
    String message = EventJson.toJson(EventEnvelope.of(new PaymentApprovedEvent(
        PAYMENT_UUID.toString(), ORDER_UUID.toString(), 13_000L, "CARD", AT)));
    given(processedEventRepository.markProcessed(any(), any())).willReturn(false);

    paymentEventService.handle(message);

    verify(orderPaymentService, never()).approve(any(), any(), anyLong(), any());
  }

  @Test
  void 처리하지_않는_eventType은_처리_기록도_남기지_않는다() {
    String message = EventJson.toJson(EventEnvelope.of(new OrderPaidEvent(
        ORDER_UUID.toString(), "ORD1", UUID.randomUUID().toString(), PAYMENT_UUID.toString(),
        13_000L, List.of(), List.of(), AT)));

    paymentEventService.handle(message);

    verifyNoInteractions(processedEventRepository, orderPaymentService);
  }

  @Test
  void 주문_UUID_형식이_틀리면_다시_처리해도_같으므로_형식_오류로_알린다() {
    EventEnvelope<EventPayload> envelope = EventEnvelope.of(new PaymentApprovedEvent(
        PAYMENT_UUID.toString(), "not-a-uuid", 13_000L, "CARD", AT));
    given(processedEventRepository.markProcessed(any(), any())).willReturn(true);

    assertThatThrownBy(() -> paymentEventService.handle(EventJson.toJson(envelope)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(EventErrorCode.EVENT_DESERIALIZE_FAILED);
  }

  private void handle(EventPayload payload) {
    given(processedEventRepository.markProcessed(any(), eq(payload.eventType())))
        .willReturn(true);
    paymentEventService.handle(EventJson.toJson(EventEnvelope.of(payload)));
  }
}
