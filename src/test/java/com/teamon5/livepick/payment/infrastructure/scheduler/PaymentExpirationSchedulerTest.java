package com.teamon5.livepick.payment.infrastructure.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.payment.application.facade.PaymentExpirationFacade;
import org.junit.jupiter.api.Test;

class PaymentExpirationSchedulerTest {

  @Test
  void 설정한_건수만큼_만료를_맡긴다() {
    PaymentExpirationFacade facade = mock(PaymentExpirationFacade.class);

    new PaymentExpirationScheduler(facade, 100).expire();

    verify(facade).expireDue(any(), eq(100));
  }
}
