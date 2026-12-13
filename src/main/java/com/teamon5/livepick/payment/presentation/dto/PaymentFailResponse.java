package com.teamon5.livepick.payment.presentation.dto;

import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.model.Payment;
import java.util.UUID;

public record PaymentFailResponse(UUID paymentId, UUID orderId, PaymentStatus status) {

  public static PaymentFailResponse from(Payment payment) {
    return new PaymentFailResponse(payment.getPaymentUuid(), payment.getOrderUuid(),
        payment.getStatus());
  }
}
