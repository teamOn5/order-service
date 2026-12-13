package com.teamon5.livepick.payment.application.service;

import java.time.LocalDateTime;
import java.util.UUID;

public interface PaymentExpirationService {

  // 만료시켰으면 true, 이미 다른 상태가 됐거나 만료 전이면 false를 돌려준다.
  boolean expire(UUID paymentUuid, LocalDateTime now);
}
