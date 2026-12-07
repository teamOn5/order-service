package com.teamon5.livepick.orderevent.infrastructure.messaging;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.orderevent.application.service.OrderOutboxRelayService;
import org.junit.jupiter.api.Test;

class OrderOutboxRelaySchedulerTest {

  @Test
  void 설정한_건수만큼_릴레이를_맡긴다() {
    OrderOutboxRelayService service = mock(OrderOutboxRelayService.class);

    new OrderOutboxRelayScheduler(service, 100).relay();

    verify(service).relayDue(any(), eq(100));
  }
}
