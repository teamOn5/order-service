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
import com.msa.common.event.auth.AccountWithdrawnEvent;
import com.msa.common.event.coupon.CouponReservationCanceledEvent;
import com.teamon5.livepick.order.application.service.OrderCancelService;
import com.teamon5.livepick.orderevent.domain.repository.ProcessedEventRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuthEventServiceImplTest {

  private static final UUID ACCOUNT_UUID = UUID.randomUUID();

  @Mock
  private ProcessedEventRepository processedEventRepository;

  @Mock
  private OrderCancelService orderCancelService;

  @InjectMocks
  private AuthEventServiceImpl authEventService;

  @Test
  void 회원_탈퇴는_처리_기록을_남기고_결제_전_주문_취소를_요청한다() {
    EventEnvelope<AccountWithdrawnEvent> envelope = EventEnvelope.of(withdrawn(ACCOUNT_UUID));
    given(processedEventRepository.markProcessed(UUID.fromString(envelope.eventId()),
        "AccountWithdrawn")).willReturn(true);

    authEventService.handle(EventJson.toJson(envelope));

    verify(orderCancelService).requestWithdrawnCancel(ACCOUNT_UUID);
  }

  @Test
  void 이미_처리한_이벤트는_주문을_건드리지_않는다() {
    given(processedEventRepository.markProcessed(any(), anyString())).willReturn(false);

    authEventService.handle(EventJson.toJson(EventEnvelope.of(withdrawn(ACCOUNT_UUID))));

    verifyNoInteractions(orderCancelService);
  }

  @Test
  void 다른_이벤트는_처리_기록_없이_건너뛴다() {
    authEventService.handle(EventJson.toJson(EventEnvelope.of(new CouponReservationCanceledEvent(
        UUID.randomUUID(), UUID.randomUUID(), "PAID_AFTER_RESERVATION_RELEASED",
        Instant.now()))));

    verifyNoInteractions(processedEventRepository, orderCancelService);
  }

  @Test
  void 계정_ID가_UUID_형식이_아니면_형식_오류로_거절한다() {
    given(processedEventRepository.markProcessed(any(), anyString())).willReturn(true);
    String message = EventJson.toJson(EventEnvelope.of(
        new AccountWithdrawnEvent("not-a-uuid", Instant.now())));

    assertThatThrownBy(() -> authEventService.handle(message))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(EventErrorCode.EVENT_DESERIALIZE_FAILED);
    verifyNoInteractions(orderCancelService);
  }

  private static AccountWithdrawnEvent withdrawn(UUID accountUuid) {
    return new AccountWithdrawnEvent(accountUuid.toString(), Instant.now());
  }
}
