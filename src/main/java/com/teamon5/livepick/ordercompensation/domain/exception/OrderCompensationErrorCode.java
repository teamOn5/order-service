package com.teamon5.livepick.ordercompensation.domain.exception;

import com.msa.common.core.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum OrderCompensationErrorCode implements ErrorCode {

  INVALID_COMPENSATION_REQUEST("ORDER40030", HttpStatus.BAD_REQUEST,
      "보상 요청 본문이 비어 있습니다."),
  INVALID_COMPENSATION_STATUS_TRANSITION("ORDER40930", HttpStatus.CONFLICT,
      "이미 끝난 보상 작업입니다.");

  private final String code;
  private final HttpStatus httpStatus;
  private final String message;

  OrderCompensationErrorCode(String code, HttpStatus httpStatus, String message) {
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
