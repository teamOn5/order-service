package com.teamon5.livepick.payment.application.service;

import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import com.teamon5.livepick.payment.application.dto.PaymentCancelCommand;
import java.time.LocalDateTime;
import java.util.UUID;

public interface PaymentCancelService {

  // 결제가 아직 없으면 Kafka가 다시 처리하도록 재시도할 예외를 던진다.
  // 승인 중이면 요청을 저장해 두고, 승인이 끝나면 PaymentPendingCancelService가 이어서 처리한다.
  void cancel(PaymentCancelCommand command, LocalDateTime now);

  // 환불 거래에 토스 취소 결과를 반영한다. 보정(P-14)이 다시 확인한 결과를 넣을 때도 쓴다.
  void completeRefund(UUID transactionUuid, PaymentGatewayResult result, LocalDateTime now);
}
