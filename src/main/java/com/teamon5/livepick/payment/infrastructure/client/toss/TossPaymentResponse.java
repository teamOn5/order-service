package com.teamon5.livepick.payment.infrastructure.client.toss;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment.PaymentGatewayCancel;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
record TossPaymentResponse(
    String paymentKey,
    String lastTransactionKey,
    String orderId,
    String status,
    String method,
    long totalAmount,
    long balanceAmount,
    OffsetDateTime approvedAt,
    Receipt receipt,
    List<Cancel> cancels) {

  PaymentGatewayPayment toGatewayPayment() {
    List<PaymentGatewayCancel> gatewayCancels = cancels == null ? List.of()
        : cancels.stream().map(Cancel::toGatewayCancel).toList();
    return new PaymentGatewayPayment(paymentKey, lastTransactionKey, orderId, status, method, totalAmount,
        balanceAmount, toLocal(approvedAt), receipt == null ? null : receipt.url(),
        gatewayCancels);
  }

  private static LocalDateTime toLocal(OffsetDateTime value) {
    return value == null ? null
        : LocalDateTime.ofInstant(value.toInstant(), ZoneId.systemDefault());
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Receipt(String url) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Cancel(String transactionKey, long cancelAmount, OffsetDateTime canceledAt,
      String cancelStatus) {

    PaymentGatewayCancel toGatewayCancel() {
      return new PaymentGatewayCancel(transactionKey, cancelAmount, toLocal(canceledAt),
          cancelStatus);
    }
  }
}
