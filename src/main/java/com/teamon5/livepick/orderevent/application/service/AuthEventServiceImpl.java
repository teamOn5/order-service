package com.teamon5.livepick.orderevent.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.EventErrorCode;
import com.msa.common.event.EventJson;
import com.msa.common.event.auth.AccountWithdrawnEvent;
import com.msa.common.event.auth.AuthEventType;
import com.teamon5.livepick.order.application.service.OrderCancelService;
import com.teamon5.livepick.orderevent.domain.repository.ProcessedEventRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 처리 기록, 탈퇴 회원 주문 취소 요청, OrderCancelRequested Outbox 저장을 한 트랜잭션으로 묶는다.
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthEventServiceImpl implements AuthEventService {

  private final ProcessedEventRepository processedEventRepository;
  private final OrderCancelService orderCancelService;

  @Override
  @Transactional
  public void handle(String message) {
    String eventType = EventJson.readEventType(message);
    if (!AuthEventType.ACCOUNT_WITHDRAWN.equals(eventType)) {
      log.debug("처리하지 않는 auth 이벤트입니다. eventType={}", eventType);
      return;
    }
    UUID eventId = uuid(EventJson.readEventId(message), "eventId");
    if (!processedEventRepository.markProcessed(eventId, eventType)) {
      log.info("이미 처리한 auth 이벤트입니다. eventId={}, eventType={}", eventId, eventType);
      return;
    }
    AccountWithdrawnEvent event =
        EventJson.fromJson(message, AccountWithdrawnEvent.class).payload();
    orderCancelService.requestWithdrawnCancel(uuid(event.accountUuid(), "accountUuid"));
  }

  private static UUID uuid(String value, String field) {
    try {
      return UUID.fromString(value);
    } catch (IllegalArgumentException | NullPointerException e) {
      throw new BusinessException(EventErrorCode.EVENT_DESERIALIZE_FAILED,
          field + " 가 UUID 형식이 아닙니다: " + value);
    }
  }
}
