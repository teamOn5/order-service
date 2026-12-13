package com.teamon5.livepick.payment.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.payment.domain.enums.PaymentPendingCancelStatus;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

// 승인 중에 받은 취소 요청이다. 승인이 끝나면 받은 값 그대로 취소를 이어서 처리한다.
@Getter
public class PaymentPendingCancel {

  private static final int MAX_CANCEL_TYPE_LENGTH = 20;
  private static final int MAX_REASON_LENGTH = 50;

  private Long id;
  private final Long paymentId;
  private final UUID cancelRequestUuid;
  private final String cancelType;
  private final List<UUID> orderItemUuids;
  private final long refundAmount;
  private final String reason;
  private PaymentPendingCancelStatus status;
  private LocalDateTime processedAt;
  private Long version;

  private PaymentPendingCancel(Long paymentId, UUID cancelRequestUuid, String cancelType,
      List<UUID> orderItemUuids, long refundAmount, String reason) {
    if (refundAmount < 0 || cancelType == null || cancelType.isBlank()
        || cancelType.length() > MAX_CANCEL_TYPE_LENGTH
        || (reason != null && reason.length() > MAX_REASON_LENGTH)) {
      throw new BusinessException(PaymentErrorCode.INVALID_PAYMENT_INFO);
    }
    this.paymentId = Objects.requireNonNull(paymentId);
    this.cancelRequestUuid = Objects.requireNonNull(cancelRequestUuid);
    this.cancelType = cancelType;
    this.orderItemUuids = List.copyOf(orderItemUuids);
    this.refundAmount = refundAmount;
    this.reason = reason;
  }

  public static PaymentPendingCancel create(Long paymentId, UUID cancelRequestUuid,
      String cancelType, List<UUID> orderItemUuids, long refundAmount, String reason) {
    PaymentPendingCancel pendingCancel = new PaymentPendingCancel(paymentId, cancelRequestUuid,
        cancelType, orderItemUuids, refundAmount, reason);
    pendingCancel.status = PaymentPendingCancelStatus.WAITING;
    return pendingCancel;
  }

  public static PaymentPendingCancel restore(Long id, Long paymentId, UUID cancelRequestUuid,
      String cancelType, List<UUID> orderItemUuids, long refundAmount, String reason,
      PaymentPendingCancelStatus status, LocalDateTime processedAt, Long version) {
    PaymentPendingCancel pendingCancel = new PaymentPendingCancel(paymentId, cancelRequestUuid,
        cancelType, orderItemUuids, refundAmount, reason);
    pendingCancel.id = id;
    pendingCancel.status = Objects.requireNonNull(status);
    pendingCancel.processedAt = processedAt;
    pendingCancel.version = version;
    return pendingCancel;
  }

  public void complete(LocalDateTime now) {
    if (status != PaymentPendingCancelStatus.WAITING) {
      throw new BusinessException(PaymentErrorCode.INVALID_PAYMENT_STATUS);
    }
    this.status = PaymentPendingCancelStatus.DONE;
    this.processedAt = Objects.requireNonNull(now);
  }
}
