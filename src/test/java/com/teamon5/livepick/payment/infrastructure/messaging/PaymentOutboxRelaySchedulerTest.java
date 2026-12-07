package com.teamon5.livepick.payment.infrastructure.messaging;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.payment.application.service.PaymentOutboxRelayService;
import org.junit.jupiter.api.Test;

class PaymentOutboxRelaySchedulerTest {

  @Test
  void 설정한_건수만큼_릴레이를_맡긴다() {
    PaymentOutboxRelayService service = mock(PaymentOutboxRelayService.class);

    new PaymentOutboxRelayScheduler(service, 100).relay();

    verify(service).relayDue(any(), eq(100));
  }
}
