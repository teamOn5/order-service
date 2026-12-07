package com.teamon5.livepick.payment.presentation.dto;

import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.model.Payment;
import java.time.LocalDateTime;
import java.util.UUID;

// 결과 확인 중(PROCESSING)이면 method·approvedAt·receiptUrl이 null이다.
public record PaymentConfirmResponse(
    UUID paymentId,
    UUID orderId,
    PaymentStatus status,
    long amount,
    String method,
    LocalDateTime approvedAt,
    String receiptUrl) {

  public static PaymentConfirmResponse from(Payment payment) {
    return new PaymentConfirmResponse(payment.getPaymentUuid(), payment.getOrderUuid(),
        payment.getStatus(), payment.getAmount(), payment.getMethod(), payment.getApprovedAt(),
        payment.getReceiptUrl());
  }
}
