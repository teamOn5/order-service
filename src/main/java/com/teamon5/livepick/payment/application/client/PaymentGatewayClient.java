package com.teamon5.livepick.payment.application.client;

import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import java.util.UUID;

// PG 호출 결과는 예외 대신 성공·실패·모름으로 돌려준다. 모름(UNKNOWN)은 조회로 보정한다(P-14).
public interface PaymentGatewayClient {

  PaymentGatewayResult confirm(String paymentKey, UUID paymentUuid, long amount,
      UUID idempotencyKey);

  PaymentGatewayResult cancel(String paymentKey, long cancelAmount, String cancelReason,
      UUID idempotencyKey);

  PaymentGatewayResult getPayment(String paymentKey);
}
