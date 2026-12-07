package com.teamon5.livepick.payment.application.service;

import com.teamon5.livepick.payment.application.dto.PaymentCancelCommand;
import java.time.LocalDateTime;

public interface PaymentCancelService {

  // 결제가 아직 없거나 승인 중이면 Kafka가 다시 처리하도록 재시도할 예외를 던진다.
  void cancel(PaymentCancelCommand command, LocalDateTime now);
}
