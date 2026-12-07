package com.teamon5.livepick.payment.infrastructure.mysql.mapper;

import com.teamon5.livepick.payment.domain.model.PaymentPendingCancel;
import com.teamon5.livepick.payment.infrastructure.mysql.entity.PaymentPendingCancelEntity;

public final class PaymentPendingCancelEntityMapper {

  private PaymentPendingCancelEntityMapper() {
  }

  public static PaymentPendingCancelEntity toEntity(PaymentPendingCancel pendingCancel) {
    return new PaymentPendingCancelEntity(pendingCancel.getId(), pendingCancel.getPaymentId(),
        pendingCancel.getCancelRequestUuid(), pendingCancel.getCancelType(),
        pendingCancel.getOrderItemUuids(), pendingCancel.getRefundAmount(),
        pendingCancel.getReason(), pendingCancel.getStatus(), pendingCancel.getProcessedAt(),
        pendingCancel.getVersion());
  }

  public static PaymentPendingCancel toDomain(PaymentPendingCancelEntity entity) {
    return PaymentPendingCancel.restore(entity.getId(), entity.getPaymentId(),
        entity.getCancelRequestUuid(), entity.getCancelType(), entity.getOrderItemUuids(),
        entity.getRefundAmount(), entity.getReason(), entity.getStatus(),
        entity.getProcessedAt(), entity.getVersion());
  }
}
