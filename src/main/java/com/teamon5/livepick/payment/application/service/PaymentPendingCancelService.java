package com.teamon5.livepick.payment.application.service;

import java.time.LocalDateTime;

public interface PaymentPendingCancelService {

  // 처리했으면 true, 아직 승인 중이거나 이미 처리된 요청이면 false를 돌려준다.
  boolean process(Long pendingCancelId, LocalDateTime now);
}
