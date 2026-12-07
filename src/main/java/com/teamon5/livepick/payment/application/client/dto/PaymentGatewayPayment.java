package com.teamon5.livepick.payment.application.client.dto;

import java.time.LocalDateTime;
import java.util.List;

// status는 PG 상태 그대로(DONE, CANCELED, PARTIAL_CANCELED 등) 둔다. 우리 상태로의 해석은 호출한 쪽이 한다.
public record PaymentGatewayPayment(
    String paymentKey,
    String orderId,
    String status,
    String method,
    long totalAmount,
    long balanceAmount,
    LocalDateTime approvedAt,
    String receiptUrl,
    List<PaymentGatewayCancel> cancels) {

  public record PaymentGatewayCancel(
      String transactionKey,
      long cancelAmount,
      LocalDateTime canceledAt,
      String cancelStatus) {
  }
}
