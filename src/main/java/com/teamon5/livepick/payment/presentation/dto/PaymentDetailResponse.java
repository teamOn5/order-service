package com.teamon5.livepick.payment.presentation.dto;

import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.model.Payment;
import java.time.LocalDateTime;
import java.util.UUID;

// 승인 전이면 method·approvedAt·receiptUrl이 null이고, failCode·failMessage는 FAILED일 때만 있다.
public record PaymentDetailResponse(
    UUID paymentId,
    UUID orderId,
    PaymentStatus status,
    long amount,
    long canceledAmount,
    String method,
    LocalDateTime approvedAt,
    String receiptUrl,
    String failCode,
    String failMessage) {

  public static PaymentDetailResponse from(Payment payment) {
    boolean failed = payment.getStatus() == PaymentStatus.FAILED;
    return new PaymentDetailResponse(payment.getPaymentUuid(), payment.getOrderUuid(),
        payment.getStatus(), payment.getAmount(), payment.getCanceledAmount(),
        payment.getMethod(), payment.getApprovedAt(), payment.getReceiptUrl(),
        failed ? payment.getFailCode() : null, failed ? payment.getFailMessage() : null);
  }
}
