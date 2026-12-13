package com.teamon5.livepick.payment.application.dto;

import com.teamon5.livepick.payment.domain.model.Payment;

// REJECTED면 PG 거절 코드·메시지가 있다.
public record PaymentConfirmResult(
    PaymentConfirmOutcome outcome,
    Payment payment,
    String failCode,
    String failMessage) {

  public static PaymentConfirmResult approved(Payment payment) {
    return new PaymentConfirmResult(PaymentConfirmOutcome.APPROVED, payment, null, null);
  }

  public static PaymentConfirmResult rejected(Payment payment, String failCode,
      String failMessage) {
    return new PaymentConfirmResult(PaymentConfirmOutcome.REJECTED, payment, failCode,
        failMessage);
  }

  public static PaymentConfirmResult pending(Payment payment) {
    return new PaymentConfirmResult(PaymentConfirmOutcome.PENDING, payment, null, null);
  }
}
