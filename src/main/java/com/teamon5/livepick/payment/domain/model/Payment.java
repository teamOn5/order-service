package com.teamon5.livepick.payment.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
public class Payment {

  // 결제 가능 시간은 주문 시각부터 잰다. 이벤트가 늦게 도착해도 결제 시간이 늘어나지 않게 하기 위함이다.
  public static final Duration PAYMENT_WINDOW = Duration.ofMinutes(15);

  private static final int MAX_ORDER_NAME_LENGTH = 100;
  private static final int MAX_PAYMENT_KEY_LENGTH = 200;
  private static final int MAX_FAIL_CODE_LENGTH = 100;
  private static final int MAX_FAIL_MESSAGE_LENGTH = 510;

  private Long id;
  private final UUID paymentUuid;
  private final UUID orderUuid;
  private final UUID accountUuid;
  private final String orderName;
  private final long amount;
  private final LocalDateTime expiresAt;
  private PaymentStatus status;
  private String paymentKey;
  private long canceledAmount;
  private String method;
  private String receiptUrl;
  private String failCode;
  private String failMessage;
  private LocalDateTime approvedAt;
  private LocalDateTime canceledAt;
  private Long version;

  private Payment(UUID paymentUuid, UUID orderUuid, UUID accountUuid, String orderName,
      long amount, LocalDateTime expiresAt) {
    if (amount <= 0 || isBlankOrLonger(orderName, MAX_ORDER_NAME_LENGTH)) {
      throw new BusinessException(PaymentErrorCode.INVALID_PAYMENT_INFO);
    }
    this.paymentUuid = Objects.requireNonNull(paymentUuid);
    this.orderUuid = Objects.requireNonNull(orderUuid);
    this.accountUuid = Objects.requireNonNull(accountUuid);
    this.orderName = orderName;
    this.amount = amount;
    this.expiresAt = Objects.requireNonNull(expiresAt);
  }

  public static Payment create(UUID orderUuid, UUID accountUuid, String orderName, long amount,
      LocalDateTime orderedAt) {
    Payment payment = new Payment(UUID.randomUUID(), orderUuid, accountUuid, orderName, amount,
        orderedAt.plus(PAYMENT_WINDOW));
    payment.status = PaymentStatus.READY;
    return payment;
  }

  public static Payment restore(Long id, UUID paymentUuid, UUID orderUuid, UUID accountUuid,
      String orderName, long amount, LocalDateTime expiresAt, PaymentStatus status,
      String paymentKey, long canceledAmount, String method, String receiptUrl, String failCode,
      String failMessage, LocalDateTime approvedAt, LocalDateTime canceledAt, Long version) {
    Payment payment = new Payment(paymentUuid, orderUuid, accountUuid, orderName, amount,
        expiresAt);
    payment.id = id;
    payment.status = Objects.requireNonNull(status);
    payment.paymentKey = paymentKey;
    payment.canceledAmount = canceledAmount;
    payment.method = method;
    payment.receiptUrl = receiptUrl;
    payment.failCode = failCode;
    payment.failMessage = failMessage;
    payment.approvedAt = approvedAt;
    payment.canceledAt = canceledAt;
    payment.version = version;
    return payment;
  }

  // 다른 사람의 결제는 있다는 사실도 알리지 않도록 없는 결제와 같은 오류로 막는다.
  public void verifyOwner(UUID requesterUuid) {
    if (!accountUuid.equals(requesterUuid)) {
      throw new BusinessException(PaymentErrorCode.PAYMENT_NOT_FOUND);
    }
  }

  // 금액이 다르면 위변조된 요청이므로 상태와 상관없이 먼저 막는다.
  public void startApproval(String paymentKey, long requestedAmount, LocalDateTime now) {
    if (requestedAmount != amount) {
      throw new BusinessException(PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH);
    }
    if (isBlankOrLonger(paymentKey, MAX_PAYMENT_KEY_LENGTH)) {
      throw new BusinessException(PaymentErrorCode.INVALID_PAYMENT_INFO);
    }
    if (status == PaymentStatus.PROCESSING) {
      throw new BusinessException(PaymentErrorCode.PAYMENT_IN_PROGRESS);
    }
    if (status != PaymentStatus.READY || isExpiredAt(now)) {
      throw new BusinessException(PaymentErrorCode.INVALID_PAYMENT_STATUS);
    }
    this.status = PaymentStatus.PROCESSING;
    this.paymentKey = paymentKey;
  }

  public void approve(String method, String receiptUrl, LocalDateTime approvedAt) {
    verifyStatus(PaymentStatus.PROCESSING);
    this.status = PaymentStatus.APPROVED;
    this.method = method;
    this.receiptUrl = receiptUrl;
    this.approvedAt = Objects.requireNonNull(approvedAt);
  }

  // 결제위젯 실패 리다이렉트는 READY에서, 승인 거절은 PROCESSING에서 온다.
  public void fail(String failCode, String failMessage) {
    if (status != PaymentStatus.READY && status != PaymentStatus.PROCESSING) {
      throw new BusinessException(PaymentErrorCode.INVALID_PAYMENT_STATUS);
    }
    if (isBlankOrLonger(failCode, MAX_FAIL_CODE_LENGTH)) {
      throw new BusinessException(PaymentErrorCode.INVALID_PAYMENT_INFO);
    }
    this.status = PaymentStatus.FAILED;
    this.failCode = failCode;
    this.failMessage = truncate(failMessage, MAX_FAIL_MESSAGE_LENGTH);
  }

  // PROCESSING은 PG 결과를 기다리는 중이라 결제됐을 수 있으므로 만료시키지 않는다.
  public void expire(LocalDateTime now) {
    verifyStatus(PaymentStatus.READY);
    if (!isExpiredAt(now)) {
      throw new BusinessException(PaymentErrorCode.INVALID_PAYMENT_STATUS);
    }
    this.status = PaymentStatus.EXPIRED;
    this.canceledAt = Objects.requireNonNull(now);
  }

  public void cancelBeforePayment(LocalDateTime now) {
    verifyStatus(PaymentStatus.READY);
    this.status = PaymentStatus.CANCELED;
    this.canceledAt = Objects.requireNonNull(now);
  }

  // 부분 환불은 D-5 결정 전까지 없으므로 승인된 결제의 남은 금액을 모두 환불한다.
  public void completeFullRefund(LocalDateTime now) {
    verifyStatus(PaymentStatus.APPROVED);
    this.status = PaymentStatus.CANCELED;
    this.canceledAmount = amount;
    this.canceledAt = Objects.requireNonNull(now);
  }

  public long remainingAmount() {
    return amount - canceledAmount;
  }

  public boolean isApprovedWith(String paymentKey) {
    return status == PaymentStatus.APPROVED && this.paymentKey.equals(paymentKey);
  }

  public boolean isExpiredAt(LocalDateTime now) {
    return !now.isBefore(expiresAt);
  }

  private void verifyStatus(PaymentStatus expected) {
    if (status != expected) {
      throw new BusinessException(PaymentErrorCode.INVALID_PAYMENT_STATUS);
    }
  }

  private static boolean isBlankOrLonger(String value, int maxLength) {
    return value == null || value.isBlank() || value.length() > maxLength;
  }

  private static String truncate(String value, int maxLength) {
    if (value == null || value.length() <= maxLength) {
      return value;
    }
    return value.substring(0, maxLength);
  }
}
