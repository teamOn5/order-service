package com.teamon5.livepick.orderevent.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.EventErrorCode;
import com.msa.common.event.EventJson;
import com.msa.common.event.payment.PaymentApprovedEvent;
import com.msa.common.event.payment.PaymentCancelFailedEvent;
import com.msa.common.event.payment.PaymentCanceledEvent;
import com.msa.common.event.payment.PaymentEventType;
import com.msa.common.event.payment.PaymentFailedEvent;
import com.teamon5.livepick.order.application.service.OrderPaymentService;
import com.teamon5.livepick.orderevent.domain.repository.ProcessedEventRepository;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Set;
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

  private static final Set<String> HANDLED_EVENT_TYPES = Set.of(PaymentEventType.APPROVED,
      PaymentEventType.FAILED, PaymentEventType.CANCELED, PaymentEventType.CANCEL_FAILED);
  // PaymentCanceled의 reason·cancelType 값이다. (payment_event_contract.md 2-3)
  private static final String REASON_EXPIRED = "EXPIRED";
  private static final String REASON_CANCEL_REQUESTED = "CANCEL_REQUESTED";
  private static final String CANCEL_TYPE_FULL = "FULL";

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
      case PaymentEventType.APPROVED -> approve(
          EventJson.fromJson(message, PaymentApprovedEvent.class).payload());
      case PaymentEventType.FAILED -> fail(
          EventJson.fromJson(message, PaymentFailedEvent.class).payload());
      case PaymentEventType.CANCELED -> canceled(
          EventJson.fromJson(message, PaymentCanceledEvent.class).payload());
      case PaymentEventType.CANCEL_FAILED -> cancelFailed(
          EventJson.fromJson(message, PaymentCancelFailedEvent.class).payload());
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

  private void canceled(PaymentCanceledEvent event) {
    UUID orderUuid = uuid(event.orderUuid(), "orderUuid");
    LocalDateTime canceledAt = time(event.canceledAt(), "canceledAt");
    if (REASON_EXPIRED.equals(event.reason())) {
      orderPaymentService.expire(orderUuid, canceledAt);
      return;
    }
    if (!REASON_CANCEL_REQUESTED.equals(event.reason())) {
      log.error("알 수 없는 결제 취소 사유라 건너뜁니다. orderUuid={}, paymentUuid={}, reason={}",
          event.orderUuid(), event.paymentUuid(), event.reason());
      return;
    }
    // 부분 취소 배분 정책이 정해지지 않아 전체 취소만 반영한다. (AGENTS.md 4-1)
    if (!CANCEL_TYPE_FULL.equals(event.cancelType())) {
      log.error("전체 취소가 아닌 결제 취소는 반영하지 않습니다. orderUuid={}, paymentUuid={}, cancelType={}",
          event.orderUuid(), event.paymentUuid(), event.cancelType());
      return;
    }
    orderPaymentService.confirmCancel(orderUuid,
        uuid(event.cancelRequestUuid(), "cancelRequestUuid"), event.canceledAmount(), canceledAt);
  }

  private void cancelFailed(PaymentCancelFailedEvent event) {
    log.warn("환불 실패로 취소 요청을 되돌립니다. orderUuid={}, cancelRequestUuid={}, failCode={}",
        event.orderUuid(), event.cancelRequestUuid(), event.failCode());
    orderPaymentService.revertCancel(uuid(event.orderUuid(), "orderUuid"),
        uuid(event.cancelRequestUuid(), "cancelRequestUuid"));
  }

  private static boolean isHandled(String eventType) {
    return HANDLED_EVENT_TYPES.contains(eventType);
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
