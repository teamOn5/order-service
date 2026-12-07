package com.teamon5.livepick.payment.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.payment.domain.enums.PaymentTransactionStatus;
import com.teamon5.livepick.payment.domain.enums.PaymentTransactionType;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

// PG 승인·취소 호출 1회를 기록한다. 결과를 모르면(UNKNOWN) 보정 때 다시 조회해 확정한다.
@Getter
public class PaymentTransaction {

  private static final int MAX_FAIL_CODE_LENGTH = 100;
  private static final int MAX_FAIL_MESSAGE_LENGTH = 510;
  private static final int MAX_CANCEL_REASON_LENGTH = 255;

  private Long id;
  private final UUID transactionUuid;
  private final Long paymentId;
  private final Long parentTransactionId;
  private final PaymentTransactionType type;
  private final long requestedAmount;
  private final String idempotencyKey;
  private final UUID cancelRequestUuid;
  private final List<UUID> orderItemUuids;
  private final String cancelReason;
  private PaymentTransactionStatus status;
  private String pgTransactionKey;
  private Integer httpStatus;
  private String failCode;
  private String failMessage;
  private LocalDateTime succeededAt;

  private PaymentTransaction(UUID transactionUuid, Long paymentId, Long parentTransactionId,
      PaymentTransactionType type, long requestedAmount, String idempotencyKey,
      UUID cancelRequestUuid, List<UUID> orderItemUuids, String cancelReason) {
    if (requestedAmount <= 0
        || (cancelReason != null && cancelReason.length() > MAX_CANCEL_REASON_LENGTH)) {
      throw new BusinessException(PaymentErrorCode.INVALID_PAYMENT_INFO);
    }
    this.transactionUuid = Objects.requireNonNull(transactionUuid);
    this.paymentId = Objects.requireNonNull(paymentId);
    this.parentTransactionId = parentTransactionId;
    this.type = Objects.requireNonNull(type);
    this.requestedAmount = requestedAmount;
    this.idempotencyKey = Objects.requireNonNull(idempotencyKey);
    this.cancelRequestUuid = cancelRequestUuid;
    this.orderItemUuids = orderItemUuids == null ? null : List.copyOf(orderItemUuids);
    this.cancelReason = cancelReason;
  }

  // 같은 거래를 다시 보내도 PG가 한 번만 처리하도록 거래 UUID를 멱등 키로 쓴다.
  public static PaymentTransaction approve(Long paymentId, long amount) {
    UUID transactionUuid = UUID.randomUUID();
    return started(new PaymentTransaction(transactionUuid, paymentId, null,
        PaymentTransactionType.APPROVE, amount, transactionUuid.toString(), null, null, null));
  }

  // 환불 뒤 트랜잭션이 롤백돼 같은 취소 요청을 다시 처리해도 PG가 같은 환불로 알아보도록
  // 거래 UUID 대신 취소 요청 UUID를 멱등 키로 쓴다.
  public static PaymentTransaction cancel(Long paymentId, Long approveTransactionId, long amount,
      UUID cancelRequestUuid, List<UUID> orderItemUuids, String cancelReason) {
    return started(new PaymentTransaction(UUID.randomUUID(), paymentId,
        Objects.requireNonNull(approveTransactionId), PaymentTransactionType.CANCEL, amount,
        Objects.requireNonNull(cancelRequestUuid).toString(), cancelRequestUuid,
        Objects.requireNonNull(orderItemUuids), cancelReason));
  }

  public static PaymentTransaction restore(Long id, UUID transactionUuid, Long paymentId,
      Long parentTransactionId, PaymentTransactionType type, long requestedAmount,
      String idempotencyKey, UUID cancelRequestUuid, List<UUID> orderItemUuids,
      String cancelReason, PaymentTransactionStatus status, String pgTransactionKey,
      Integer httpStatus, String failCode, String failMessage, LocalDateTime succeededAt) {
    PaymentTransaction transaction = new PaymentTransaction(transactionUuid, paymentId,
        parentTransactionId, type, requestedAmount, idempotencyKey, cancelRequestUuid,
        orderItemUuids, cancelReason);
    transaction.id = id;
    transaction.status = Objects.requireNonNull(status);
    transaction.pgTransactionKey = pgTransactionKey;
    transaction.httpStatus = httpStatus;
    transaction.failCode = failCode;
    transaction.failMessage = failMessage;
    transaction.succeededAt = succeededAt;
    return transaction;
  }

  public void succeed(String pgTransactionKey, LocalDateTime now) {
    verifyNotFinished();
    this.status = PaymentTransactionStatus.SUCCEEDED;
    this.pgTransactionKey = pgTransactionKey;
    this.succeededAt = Objects.requireNonNull(now);
  }

  public void fail(Integer httpStatus, String failCode, String failMessage) {
    verifyNotFinished();
    if (failCode == null || failCode.isBlank() || failCode.length() > MAX_FAIL_CODE_LENGTH) {
      throw new BusinessException(PaymentErrorCode.INVALID_PAYMENT_INFO);
    }
    this.status = PaymentTransactionStatus.FAILED;
    this.httpStatus = httpStatus;
    this.failCode = failCode;
    this.failMessage = truncate(failMessage);
  }

  // 결과를 모르는 거래는 보정 대상으로 남긴다. 실패로 확정하지 않으므로 실패 코드는 남기지 않는다.
  public void markUnknown(Integer httpStatus, String detail) {
    if (status != PaymentTransactionStatus.PROCESSING) {
      throw new BusinessException(PaymentErrorCode.INVALID_PAYMENT_STATUS);
    }
    this.status = PaymentTransactionStatus.UNKNOWN;
    this.httpStatus = httpStatus;
    this.failMessage = truncate(detail);
  }

  private static PaymentTransaction started(PaymentTransaction transaction) {
    transaction.status = PaymentTransactionStatus.PROCESSING;
    return transaction;
  }

  // UNKNOWN은 보정에서 PG 조회 결과로 성공·실패를 확정할 수 있다.
  private void verifyNotFinished() {
    if (status != PaymentTransactionStatus.PROCESSING
        && status != PaymentTransactionStatus.UNKNOWN) {
      throw new BusinessException(PaymentErrorCode.INVALID_PAYMENT_STATUS);
    }
  }

  private static String truncate(String value) {
    if (value == null || value.length() <= MAX_FAIL_MESSAGE_LENGTH) {
      return value;
    }
    return value.substring(0, MAX_FAIL_MESSAGE_LENGTH);
  }
}
