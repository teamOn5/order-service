package com.teamon5.livepick.payment.application.service;

import com.teamon5.livepick.payment.application.dto.PaymentCancelCommand;
import java.time.LocalDateTime;

public interface PaymentCancelService {

  // 결제가 아직 없으면 Kafka가 다시 처리하도록 재시도할 예외를 던진다.
  // 승인 중이면 요청을 저장해 두고, 승인이 끝나면 PaymentPendingCancelService가 이어서 처리한다.
  void cancel(PaymentCancelCommand command, LocalDateTime now);
}
