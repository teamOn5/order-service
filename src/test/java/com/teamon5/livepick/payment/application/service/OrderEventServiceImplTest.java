package com.teamon5.livepick.payment.application.service;

import static com.teamon5.livepick.payment.application.service.OrderCreatedFixture.FINAL_AMOUNT;
import static com.teamon5.livepick.payment.application.service.OrderCreatedFixture.ORDERED_AT;
import static com.teamon5.livepick.payment.application.service.OrderCreatedFixture.message;
import static com.teamon5.livepick.payment.application.service.OrderCreatedFixture.orderCreated;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventErrorCode;
import com.msa.common.event.EventJson;
import com.msa.common.event.order.OrderCancelRequestedEvent;
import com.msa.common.event.order.OrderCreatedEvent;
import com.msa.common.event.order.OrderPaidEvent;
import com.teamon5.livepick.payment.application.dto.PaymentCancelCommand;
import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.repository.PaymentProcessedEventRepository;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderEventServiceImplTest {

  private static final UUID ORDER_UUID = UUID.randomUUID();

  @Mock
  private PaymentProcessedEventRepository paymentProcessedEventRepository;

  @Mock
  private PaymentRepository paymentRepository;

  @Mock
  private PaymentCancelService paymentCancelService;

  @InjectMocks
  private OrderEventServiceImpl orderEventService;

  @Test
  void 주문_생성을_받으면_주문_시각부터_15분_동안_결제할_수_있는_결제를_만든다() {
    OrderCreatedEvent event = orderCreated(ORDER_UUID.toString(), FINAL_AMOUNT);
    String message = message(event);
    given(paymentProcessedEventRepository.markProcessed(
        UUID.fromString(EventJson.readEventId(message)), "OrderCreated")).willReturn(true);
    given(paymentRepository.findByOrderUuid(ORDER_UUID)).willReturn(Optional.empty());

    orderEventService.handle(message);

    ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
    verify(paymentRepository).save(saved.capture());
    Payment payment = saved.getValue();
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.READY);
    assertThat(payment.getOrderUuid()).isEqualTo(ORDER_UUID);
    assertThat(payment.getAccountUuid()).isEqualTo(UUID.fromString(event.accountUuid()));
    assertThat(payment.getOrderName()).isEqualTo("머그 외 1건");
    assertThat(payment.getAmount()).isEqualTo(FINAL_AMOUNT);
    assertThat(payment.getExpiresAt()).isEqualTo(
        LocalDateTime.ofInstant(ORDERED_AT, ZoneId.systemDefault()).plusMinutes(15));
  }

  @Test
  void 이미_처리한_이벤트는_결제를_다시_만들지_않는다() {
    given(paymentProcessedEventRepository.markProcessed(any(), any())).willReturn(false);

    orderEventService.handle(message(orderCreated(ORDER_UUID.toString(), FINAL_AMOUNT)));

    verifyNoInteractions(paymentRepository);
  }

  @Test
  void 같은_주문의_결제가_이미_있으면_새로_만들지_않는다() {
    given(paymentProcessedEventRepository.markProcessed(any(), any())).willReturn(true);
    given(paymentRepository.findByOrderUuid(ORDER_UUID)).willReturn(Optional.of(
        Payment.create(ORDER_UUID, UUID.randomUUID(), "머그", FINAL_AMOUNT,
            LocalDateTime.now())));

    orderEventService.handle(message(orderCreated(ORDER_UUID.toString(), FINAL_AMOUNT)));

    verify(paymentRepository, never()).save(any());
  }

  @Test
  void 처리하지_않는_eventType은_처리_기록도_남기지_않는다() {
    String message = EventJson.toJson(EventEnvelope.of(new OrderPaidEvent(
        ORDER_UUID.toString(), "ORD1", UUID.randomUUID().toString(),
        UUID.randomUUID().toString(), FINAL_AMOUNT, List.of(), List.of(), ORDERED_AT)));

    orderEventService.handle(message);

    verifyNoInteractions(paymentProcessedEventRepository, paymentRepository,
        paymentCancelService);
  }

  @Test
  void 결제_금액이_0원이면_다시_처리해도_같으므로_재시도_없이_DLQ로_가는_오류로_알린다() {
    given(paymentProcessedEventRepository.markProcessed(any(), any())).willReturn(true);
    given(paymentRepository.findByOrderUuid(ORDER_UUID)).willReturn(Optional.empty());

    assertThatThrownBy(() -> orderEventService.handle(
        message(orderCreated(ORDER_UUID.toString(), 0L))))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.INVALID_PAYMENT_INFO);
  }

  @Test
  void 주문_UUID_형식이_틀리면_형식_오류로_알린다() {
    given(paymentProcessedEventRepository.markProcessed(any(), any())).willReturn(true);

    assertThatThrownBy(() -> orderEventService.handle(
        message(orderCreated("not-a-uuid", FINAL_AMOUNT))))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(EventErrorCode.EVENT_DESERIALIZE_FAILED);
  }

  @Test
  void 주문_취소_요청을_받으면_처리_기록을_남기고_취소_요청_값을_그대로_넘긴다() {
    UUID cancelRequest = UUID.randomUUID();
    UUID item = UUID.randomUUID();
    String message = cancelMessage(cancelRequest.toString(), List.of(item.toString()));
    given(paymentProcessedEventRepository.markProcessed(
        UUID.fromString(EventJson.readEventId(message)), "OrderCancelRequested"))
        .willReturn(true);

    orderEventService.handle(message);

    ArgumentCaptor<PaymentCancelCommand> command =
        ArgumentCaptor.forClass(PaymentCancelCommand.class);
    verify(paymentCancelService).cancel(command.capture(), any());
    assertThat(command.getValue()).isEqualTo(new PaymentCancelCommand(ORDER_UUID, cancelRequest,
        "FULL", List.of(item), FINAL_AMOUNT, "BUYER_REQUEST"));
  }

  @Test
  void 이미_처리한_취소_요청은_다시_취소하지_않는다() {
    given(paymentProcessedEventRepository.markProcessed(any(), any())).willReturn(false);

    orderEventService.handle(cancelMessage(UUID.randomUUID().toString(), List.of()));

    verifyNoInteractions(paymentCancelService);
  }

  @Test
  void 취소_요청_UUID나_상품_목록_형식이_틀리면_형식_오류로_알린다() {
    given(paymentProcessedEventRepository.markProcessed(any(), any())).willReturn(true);

    assertThatThrownBy(() -> orderEventService.handle(cancelMessage("bad", List.of())))
        .extracting("errorCode")
        .isEqualTo(EventErrorCode.EVENT_DESERIALIZE_FAILED);
    assertThatThrownBy(() -> orderEventService.handle(
        cancelMessage(UUID.randomUUID().toString(), null)))
        .extracting("errorCode")
        .isEqualTo(EventErrorCode.EVENT_DESERIALIZE_FAILED);
    verifyNoInteractions(paymentCancelService);
  }

  private static String cancelMessage(String cancelRequestUuid, List<String> orderItemUuids) {
    return EventJson.toJson(EventEnvelope.of(new OrderCancelRequestedEvent(
        ORDER_UUID.toString(), cancelRequestUuid, UUID.randomUUID().toString(), "FULL",
        orderItemUuids, FINAL_AMOUNT, "BUYER", "BUYER_REQUEST", "단순 변심", ORDERED_AT)));
  }
}
