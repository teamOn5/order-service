package com.teamon5.livepick.orderevent.application.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventErrorCode;
import com.msa.common.event.EventJson;
import com.msa.common.event.coupon.CouponExpiringEvent;
import com.msa.common.event.coupon.CouponReservationCanceledEvent;
import com.teamon5.livepick.order.application.service.OrderCancelService;
import com.teamon5.livepick.orderevent.domain.repository.ProcessedEventRepository;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CouponEventServiceImplTest {

  private static final UUID ORDER_UUID = UUID.randomUUID();

  @Mock
  private ProcessedEventRepository processedEventRepository;

  @Mock
  private OrderCancelService orderCancelService;

  @InjectMocks
  private CouponEventServiceImpl couponEventService;

  @Test
  void 쿠폰_예약_취소는_처리_기록을_남기고_주문_취소를_요청한다() {
    EventEnvelope<CouponReservationCanceledEvent> envelope = EventEnvelope.of(
        reservationCanceled(ORDER_UUID));
    given(processedEventRepository.markProcessed(UUID.fromString(envelope.eventId()),
        "CouponReservationCanceled")).willReturn(true);

    couponEventService.handle(EventJson.toJson(envelope));

    verify(orderCancelService).requestCouponReleasedCancel(ORDER_UUID);
  }

  @Test
  void 이미_처리한_이벤트는_주문을_건드리지_않는다() {
    given(processedEventRepository.markProcessed(any(), anyString())).willReturn(false);

    couponEventService.handle(EventJson.toJson(EventEnvelope.of(reservationCanceled(ORDER_UUID))));

    verifyNoInteractions(orderCancelService);
  }

  @Test
  void 다른_쿠폰_이벤트는_처리_기록_없이_건너뛴다() {
    UUID id = UUID.randomUUID();
    couponEventService.handle(EventJson.toJson(EventEnvelope.of(new CouponExpiringEvent(
        id, id, id, id, id, "쿠폰", 10_000L, LocalDateTime.now()))));

    verifyNoInteractions(processedEventRepository, orderCancelService);
  }

  @Test
  void 주문_ID가_없으면_형식_오류로_거절한다() {
    given(processedEventRepository.markProcessed(any(), anyString())).willReturn(true);
    // 1.8.1+ 이벤트는 aggregateUuid로 orderUuid를 쓰므로 정상 메시지에서 orderUuid만 null로 바꾼다.
    UUID orderUuid = UUID.randomUUID();
    String message = EventJson.toJson(EventEnvelope.of(reservationCanceled(orderUuid)))
        .replace("\"orderUuid\":\"" + orderUuid + "\"", "\"orderUuid\":null");

    assertThatThrownBy(() -> couponEventService.handle(message))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(EventErrorCode.EVENT_DESERIALIZE_FAILED);
    verifyNoInteractions(orderCancelService);
  }

  private static CouponReservationCanceledEvent reservationCanceled(UUID orderUuid) {
    return new CouponReservationCanceledEvent(orderUuid, UUID.randomUUID(),
        "PAID_AFTER_RESERVATION_RELEASED", Instant.now());
  }
}
