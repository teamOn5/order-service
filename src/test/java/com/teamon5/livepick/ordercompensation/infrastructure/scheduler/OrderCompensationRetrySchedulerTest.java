package com.teamon5.livepick.ordercompensation.infrastructure.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.ordercompensation.application.service.OrderCompensationRetryService;
import org.junit.jupiter.api.Test;

class OrderCompensationRetrySchedulerTest {

  @Test
  void 설정한_건수만큼_재시도를_맡긴다() {
    OrderCompensationRetryService service = mock(OrderCompensationRetryService.class);

    new OrderCompensationRetryScheduler(service, 50).retry();

    verify(service).retryDue(any(), eq(50));
  }
}
