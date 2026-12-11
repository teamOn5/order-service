package com.teamon5.livepick.orderevent.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.EventErrorCode;
import com.msa.common.event.EventJson;
import com.msa.common.event.coupon.CouponEventType;
import com.msa.common.event.coupon.CouponReservationCanceledEvent;
import com.teamon5.livepick.order.application.service.OrderCancelService;
import com.teamon5.livepick.orderevent.domain.repository.ProcessedEventRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 처리 기록, 주문 취소 요청, OrderCancelRequested Outbox 저장을 한 트랜잭션으로 묶는다.
@Slf4j
@Service
@RequiredArgsConstructor
public class CouponEventServiceImpl implements CouponEventService {

  private final ProcessedEventRepository processedEventRepository;
  private final OrderCancelService orderCancelService;

  @Override
  @Transactional
  public void handle(String message) {
    String eventType = EventJson.readEventType(message);
    if (!CouponEventType.RESERVATION_CANCELED.equals(eventType)) {
      log.debug("처리하지 않는 쿠폰 이벤트입니다. eventType={}", eventType);
      return;
    }
    UUID eventId = uuid(EventJson.readEventId(message));
    if (!processedEventRepository.markProcessed(eventId, eventType)) {
      log.info("이미 처리한 쿠폰 이벤트입니다. eventId={}, eventType={}", eventId, eventType);
      return;
    }
    CouponReservationCanceledEvent event =
        EventJson.fromJson(message, CouponReservationCanceledEvent.class).payload();
    if (event.orderUuid() == null) {
      throw new BusinessException(EventErrorCode.EVENT_DESERIALIZE_FAILED, "orderUuid 가 없습니다.");
    }
    log.warn("쿠폰 예약이 해제된 뒤 결제된 주문을 취소 요청합니다. orderUuid={}, userCouponUuid={},"
        + " reason={}", event.orderUuid(), event.userCouponUuid(), event.reason());
    orderCancelService.requestCouponReleasedCancel(event.orderUuid());
  }

  private static UUID uuid(String value) {
    try {
      return UUID.fromString(value);
    } catch (IllegalArgumentException | NullPointerException e) {
      throw new BusinessException(EventErrorCode.EVENT_DESERIALIZE_FAILED,
          "eventId 가 UUID 형식이 아닙니다: " + value);
    }
  }
}
