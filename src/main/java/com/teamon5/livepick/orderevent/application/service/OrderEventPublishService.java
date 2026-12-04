package com.teamon5.livepick.orderevent.application.service;

import com.msa.common.event.EventPayload;

public interface OrderEventPublishService {

  // 상태 변경과 같은 트랜잭션에서 Outbox에 저장한다. 실제 Kafka 전송은 릴레이가 한다.
  void publish(EventPayload payload);
}
