package com.teamon5.livepick.payment.presentation.dto;

import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.model.Payment;
import java.time.LocalDateTime;
import java.util.UUID;

public record PaymentPrepareResponse(
    UUID paymentId,
    UUID orderId,
    String orderName,
    long amount,
    UUID customerKey,
    PaymentStatus status,
    LocalDateTime expiresAt) {

  public static PaymentPrepareResponse from(Payment payment) {
    return new PaymentPrepareResponse(payment.getPaymentUuid(), payment.getOrderUuid(),
        payment.getOrderName(), payment.getAmount(), payment.getAccountUuid(),
        payment.getStatus(), payment.getExpiresAt());
  }
}
