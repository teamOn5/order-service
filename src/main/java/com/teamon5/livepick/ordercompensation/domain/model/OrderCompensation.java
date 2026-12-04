package com.teamon5.livepick.ordercompensation.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationAction;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationStatus;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationTarget;
import com.teamon5.livepick.ordercompensation.domain.exception.OrderCompensationErrorCode;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
public class OrderCompensation {

  private static final int MAX_ERROR_LENGTH = 1000;

  private Long id;
  private final UUID compensationUuid;
  private final UUID orderUuid;
  private final CompensationTarget targetService;
  private final CompensationAction action;
  private final String requestPayload;
  private CompensationStatus status;
  private int retryCount;
  private LocalDateTime nextRetryAt;
  private String lastError;

  private OrderCompensation(UUID compensationUuid, UUID orderUuid,
      CompensationTarget targetService, CompensationAction action, String requestPayload) {
    if (requestPayload == null || requestPayload.isBlank()) {
      throw new BusinessException(OrderCompensationErrorCode.INVALID_COMPENSATION_REQUEST);
    }
    this.compensationUuid = Objects.requireNonNull(compensationUuid);
    this.orderUuid = Objects.requireNonNull(orderUuid);
    this.targetService = Objects.requireNonNull(targetService);
    this.action = Objects.requireNonNull(action);
    this.requestPayload = requestPayload;
  }

  public static OrderCompensation create(UUID orderUuid, CompensationTarget targetService,
      CompensationAction action, String requestPayload, LocalDateTime now) {
    OrderCompensation compensation = new OrderCompensation(UUID.randomUUID(), orderUuid,
        targetService, action, requestPayload);
    compensation.status = CompensationStatus.PENDING;
    compensation.nextRetryAt = Objects.requireNonNull(now);
    return compensation;
  }

  public static OrderCompensation restore(Long id, UUID compensationUuid, UUID orderUuid,
      CompensationTarget targetService, CompensationAction action, String requestPayload,
      CompensationStatus status, int retryCount, LocalDateTime nextRetryAt, String lastError) {
    OrderCompensation compensation = new OrderCompensation(compensationUuid, orderUuid,
        targetService, action, requestPayload);
    compensation.id = id;
    compensation.status = Objects.requireNonNull(status);
    compensation.retryCount = retryCount;
    compensation.nextRetryAt = nextRetryAt;
    compensation.lastError = lastError;
    return compensation;
  }

  public void markSucceeded() {
    verifyPending();
    this.status = CompensationStatus.SUCCEEDED;
    this.nextRetryAt = null;
  }

  // 최대 횟수까지 실패하면 자동 재시도를 멈추고 운영자가 확인하도록 GAVE_UP으로 남긴다.
  public void recordFailure(String error, LocalDateTime now) {
    verifyPending();
    this.retryCount++;
    this.lastError = truncate(error);
    if (retryCount >= RetryBackoff.MAX_ATTEMPTS) {
      this.status = CompensationStatus.GAVE_UP;
      this.nextRetryAt = null;
      return;
    }
    this.nextRetryAt = now.plus(RetryBackoff.delayAfter(retryCount));
  }

  private void verifyPending() {
    if (status != CompensationStatus.PENDING) {
      throw new BusinessException(
          OrderCompensationErrorCode.INVALID_COMPENSATION_STATUS_TRANSITION);
    }
  }

  private static String truncate(String error) {
    if (error == null || error.length() <= MAX_ERROR_LENGTH) {
      return error;
    }
    return error.substring(0, MAX_ERROR_LENGTH);
  }
}
