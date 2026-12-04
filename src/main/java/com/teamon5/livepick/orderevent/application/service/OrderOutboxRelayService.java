package com.teamon5.livepick.orderevent.application.service;

import java.time.LocalDateTime;

public interface OrderOutboxRelayService {

  // 보낼 때가 된 Outbox 건을 batchSize건까지 Kafka로 보내고, 이 인스턴스가 처리한 건수를 돌려준다.
  int relayDue(LocalDateTime now, int batchSize);
}
