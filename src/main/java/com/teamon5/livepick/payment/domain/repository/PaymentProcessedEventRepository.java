package com.teamon5.livepick.payment.domain.repository;

import java.util.UUID;

public interface PaymentProcessedEventRepository {

  // 처음 받은 이벤트면 처리 기록을 남기고 true, 이미 처리했거나 처리 중이면 false를 돌려준다.
  boolean markProcessed(UUID eventId, String eventType);
}
