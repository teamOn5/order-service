package com.teamon5.livepick.payment.infrastructure.mysql.mapper;

import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import com.teamon5.livepick.payment.infrastructure.mysql.entity.PaymentTransactionEntity;

public final class PaymentTransactionEntityMapper {

  private PaymentTransactionEntityMapper() {
  }

  public static PaymentTransactionEntity toEntity(PaymentTransaction transaction) {
    return new PaymentTransactionEntity(transaction.getId(), transaction.getTransactionUuid(),
        transaction.getPaymentId(), transaction.getParentTransactionId(), transaction.getType(),
        transaction.getRequestedAmount(), transaction.getStatus(),
        transaction.getIdempotencyKey(), transaction.getPgTransactionKey(),
        transaction.getCancelRequestUuid(), transaction.getOrderItemUuids(),
        transaction.getCancelReason(), transaction.getHttpStatus(), transaction.getFailCode(),
        transaction.getFailMessage(), transaction.getSucceededAt(),
        transaction.getReconcileCount(), transaction.getNextReconcileAt());
  }

  public static PaymentTransaction toDomain(PaymentTransactionEntity entity) {
    return PaymentTransaction.restore(entity.getId(), entity.getTransactionUuid(),
        entity.getPaymentId(), entity.getParentTransactionId(), entity.getType(),
        entity.getRequestedAmount(), entity.getIdempotencyKey(), entity.getCancelRequestUuid(),
        entity.getOrderItemUuids(), entity.getCancelReason(), entity.getStatus(),
        entity.getPgTransactionKey(), entity.getHttpStatus(), entity.getFailCode(),
        entity.getFailMessage(), entity.getSucceededAt(), entity.getReconcileCount(),
        entity.getNextReconcileAt());
  }
}
