package com.teamon5.livepick.payment.domain.exception;

import com.msa.common.core.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum PaymentErrorCode implements ErrorCode {

  PAYMENT_AMOUNT_MISMATCH("PAYMENT4000", HttpStatus.BAD_REQUEST, "결제 금액이 주문 금액과 다릅니다."),
  INVALID_PAYMENT_INFO("PAYMENT4001", HttpStatus.BAD_REQUEST,
      "결제 금액은 1원 이상이어야 하고, 주문명은 1~100자, 결제 키는 1~200자, 실패 코드는 1~100자여야 합니다."),
  INVALID_OUTBOX_EVENT("PAYMENT4002", HttpStatus.BAD_REQUEST,
      "이벤트 타입은 50자, 집계 타입은 30자, 토픽은 100자 이하여야 하고 본문이 있어야 합니다."),
  PAYMENT_REJECTED("PAYMENT4020", HttpStatus.PAYMENT_REQUIRED, "결제가 승인되지 않았습니다."),
  PAYMENT_NOT_FOUND("PAYMENT4040", HttpStatus.NOT_FOUND, "결제를 찾을 수 없습니다."),
  PAYMENT_NOT_READY("PAYMENT4090", HttpStatus.CONFLICT, "결제를 준비하고 있습니다. 잠시 후 다시 시도해 주세요."),
  PAYMENT_IN_PROGRESS("PAYMENT4091", HttpStatus.CONFLICT, "결제를 처리하고 있습니다."),
  INVALID_PAYMENT_STATUS("PAYMENT4092", HttpStatus.CONFLICT, "현재 결제 상태에서 처리할 수 없습니다."),
  INVALID_OUTBOX_STATUS_TRANSITION("PAYMENT4093", HttpStatus.CONFLICT,
      "이미 발행했거나 발행을 포기한 이벤트입니다.");

  private final String code;
  private final HttpStatus httpStatus;
  private final String message;

  PaymentErrorCode(String code, HttpStatus httpStatus, String message) {
    this.code = code;
    this.httpStatus = httpStatus;
    this.message = message;
  }

  @Override
  public HttpStatus status() {
    return httpStatus;
  }

  @Override
  public String code() {
    return code;
  }

  @Override
  public String message() {
    return message;
  }
}
