package com.teamon5.livepick.payment.application.service;

import com.teamon5.livepick.payment.domain.model.Payment;
import java.time.LocalDateTime;
import java.util.UUID;

public interface PaymentFailureService {

  Payment fail(UUID accountUuid, UUID paymentUuid, String failCode, String failMessage,
      LocalDateTime now);
}
