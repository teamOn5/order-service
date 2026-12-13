package com.teamon5.livepick.payment.application.service;

import java.time.LocalDateTime;
import java.util.UUID;

public interface PaymentReconciliationService {

  // 결과를 모르는 거래 한 건을 토스 조회로 다시 확인해 확정한다. 여전히 모르면 다음 확인으로 미룬다.
  void reconcile(UUID transactionUuid, LocalDateTime now);
}
