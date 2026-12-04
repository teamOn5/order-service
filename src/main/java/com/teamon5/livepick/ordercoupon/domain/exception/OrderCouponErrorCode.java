package com.teamon5.livepick.ordercoupon.domain.exception;

import com.msa.common.core.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum OrderCouponErrorCode implements ErrorCode {

  INVALID_COUPON_SNAPSHOT("ORDER40020", HttpStatus.BAD_REQUEST,
      "쿠폰명은 1자 이상 100자 이하, 쿠폰 설명은 500자 이하여야 합니다."),
  INVALID_COUPON_DISCOUNT_VALUE("ORDER40021", HttpStatus.BAD_REQUEST,
      "쿠폰 할인 정책이나 할인액이 올바르지 않습니다."),
  COUPON_NOT_APPLICABLE("ORDER40022", HttpStatus.BAD_REQUEST,
      "이 주문에 사용할 수 없는 쿠폰입니다."),
  INVALID_COUPON_RESERVATION_TRANSITION("ORDER40920", HttpStatus.CONFLICT,
      "현재 쿠폰 예약 상태에서 처리할 수 없습니다."),
  COUPON_ALREADY_RESERVED("ORDER40921", HttpStatus.CONFLICT, "다른 주문에서 사용 중인 쿠폰입니다.");

  private final String code;
  private final HttpStatus httpStatus;
  private final String message;

  OrderCouponErrorCode(String code, HttpStatus httpStatus, String message) {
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
