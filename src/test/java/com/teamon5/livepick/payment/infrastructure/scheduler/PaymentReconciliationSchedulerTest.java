package com.teamon5.livepick.payment.infrastructure.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.payment.application.facade.PaymentReconciliationFacade;
import org.junit.jupiter.api.Test;

class PaymentReconciliationSchedulerTest {

  @Test
  void 설정한_건수만큼_보정을_맡긴다() {
    PaymentReconciliationFacade facade = mock(PaymentReconciliationFacade.class);

    new PaymentReconciliationScheduler(facade, 100).reconcile();

    verify(facade).reconcileDue(any(), eq(100));
  }
}
