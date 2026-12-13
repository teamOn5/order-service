package com.teamon5.livepick.payment.application.dto;

import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.model.PaymentTransaction;

// transaction이 null이면 같은 paymentKey로 이미 승인된 결제라 PG를 다시 부르지 않는다.
public record PaymentApprovalStart(Payment payment, PaymentTransaction transaction) {

  public static PaymentApprovalStart started(Payment payment, PaymentTransaction transaction) {
    return new PaymentApprovalStart(payment, transaction);
  }

  public static PaymentApprovalStart alreadyApproved(Payment payment) {
    return new PaymentApprovalStart(payment, null);
  }

  public boolean isAlreadyApproved() {
    return transaction == null;
  }
}
