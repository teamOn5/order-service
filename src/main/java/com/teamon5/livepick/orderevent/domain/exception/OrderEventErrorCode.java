package com.teamon5.livepick.orderevent.domain.exception;

import com.msa.common.core.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum OrderEventErrorCode implements ErrorCode {

  INVALID_OUTBOX_EVENT("ORDER40040", HttpStatus.BAD_REQUEST,
      "이벤트 타입은 50자, 집계 타입은 30자, 토픽은 100자 이하여야 하고 본문이 있어야 합니다."),
  INVALID_OUTBOX_STATUS_TRANSITION("ORDER40940", HttpStatus.CONFLICT,
      "이미 발행했거나 발행을 포기한 이벤트입니다.");

  private final String code;
  private final HttpStatus httpStatus;
  private final String message;

  OrderEventErrorCode(String code, HttpStatus httpStatus, String message) {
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
