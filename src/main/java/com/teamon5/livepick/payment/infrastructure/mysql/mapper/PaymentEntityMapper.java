package com.teamon5.livepick.payment.infrastructure.mysql.mapper;

import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.infrastructure.mysql.entity.PaymentEntity;

public final class PaymentEntityMapper {

  private PaymentEntityMapper() {
  }

  public static PaymentEntity toEntity(Payment payment) {
    return new PaymentEntity(payment.getId(), payment.getPaymentUuid(), payment.getOrderUuid(),
        payment.getAccountUuid(), payment.getOrderName(), payment.getPaymentKey(),
        payment.getAmount(), payment.getCanceledAmount(), payment.getStatus(),
        payment.getMethod(), payment.getReceiptUrl(), payment.getFailCode(),
        payment.getFailMessage(), payment.getExpiresAt(), payment.getApprovedAt(),
        payment.getCanceledAt(), payment.getVersion());
  }

  public static Payment toDomain(PaymentEntity entity) {
    return Payment.restore(entity.getId(), entity.getPaymentUuid(), entity.getOrderUuid(),
        entity.getAccountUuid(), entity.getOrderName(), entity.getAmount(),
        entity.getExpiresAt(), entity.getStatus(), entity.getPaymentKey(),
        entity.getCanceledAmount(), entity.getMethod(), entity.getReceiptUrl(),
        entity.getFailCode(), entity.getFailMessage(), entity.getApprovedAt(),
        entity.getCanceledAt(), entity.getVersion());
  }
}
