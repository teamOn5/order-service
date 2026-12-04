package com.teamon5.livepick.orderevent.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.EventErrorCode;
import com.msa.common.event.EventJson;
import com.teamon5.livepick.order.application.service.OrderPaymentService;
import com.teamon5.livepick.orderevent.application.dto.PaymentApprovedEvent;
import com.teamon5.livepick.orderevent.application.dto.PaymentFailedEvent;
import com.teamon5.livepick.orderevent.domain.repository.ProcessedEventRepository;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 처리 기록, 주문 상태 변경, 결과 이벤트 Outbox 저장을 한 트랜잭션으로 묶는다.
// 중간에 실패하면 처리 기록도 롤백되어 다시 받았을 때 처음부터 처리한다.
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentEventServiceImpl implements PaymentEventService {

  private final ProcessedEventRepository processedEventRepository;
  private final OrderPaymentService orderPaymentService;

  @Override
  @Transactional
  public void handle(String message) {
    String eventType = EventJson.readEventType(message);
    if (!isHandled(eventType)) {
      log.debug("처리하지 않는 결제 이벤트입니다. eventType={}", eventType);
      return;
    }
    UUID eventId = uuid(EventJson.readEventId(message), "eventId");
    if (!processedEventRepository.markProcessed(eventId, eventType)) {
      log.info("이미 처리한 결제 이벤트입니다. eventId={}, eventType={}", eventId, eventType);
      return;
    }
    switch (eventType) {
      case PaymentApprovedEvent.EVENT_TYPE -> approve(
          EventJson.fromJson(message, PaymentApprovedEvent.class).payload());
      case PaymentFailedEvent.EVENT_TYPE -> fail(
          EventJson.fromJson(message, PaymentFailedEvent.class).payload());
      default -> throw new IllegalStateException("처리 대상인데 분기가 없습니다: " + eventType);
    }
  }

  private void approve(PaymentApprovedEvent event) {
    orderPaymentService.approve(uuid(event.orderUuid(), "orderUuid"),
        uuid(event.paymentUuid(), "paymentUuid"), event.approvedAmount(),
        time(event.approvedAt(), "approvedAt"));
  }

  private void fail(PaymentFailedEvent event) {
    log.info("결제 실패를 반영합니다. orderUuid={}, paymentUuid={}, failCode={}",
        event.orderUuid(), event.paymentUuid(), event.failCode());
    orderPaymentService.fail(uuid(event.orderUuid(), "orderUuid"),
        time(event.failedAt(), "failedAt"));
  }

  private static boolean isHandled(String eventType) {
    return PaymentApprovedEvent.EVENT_TYPE.equals(eventType)
        || PaymentFailedEvent.EVENT_TYPE.equals(eventType);
  }

  private static UUID uuid(String value, String field) {
    try {
      return UUID.fromString(value);
    } catch (IllegalArgumentException | NullPointerException e) {
      throw new BusinessException(EventErrorCode.EVENT_DESERIALIZE_FAILED,
          field + " 가 UUID 형식이 아닙니다: " + value);
    }
  }

  private static LocalDateTime time(Instant value, String field) {
    if (value == null) {
      throw new BusinessException(EventErrorCode.EVENT_DESERIALIZE_FAILED, field + " 가 없습니다.");
    }
    return LocalDateTime.ofInstant(value, ZoneId.systemDefault());
  }
}
