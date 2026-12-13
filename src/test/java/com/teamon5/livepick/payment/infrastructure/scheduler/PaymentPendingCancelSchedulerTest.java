package com.teamon5.livepick.payment.infrastructure.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.payment.application.facade.PaymentPendingCancelFacade;
import org.junit.jupiter.api.Test;

class PaymentPendingCancelSchedulerTest {

  @Test
  void 설정한_건수만큼_대기_취소_처리를_맡긴다() {
    PaymentPendingCancelFacade facade = mock(PaymentPendingCancelFacade.class);

    new PaymentPendingCancelScheduler(facade, 100).process();

    verify(facade).processDue(any(), eq(100));
  }
}
