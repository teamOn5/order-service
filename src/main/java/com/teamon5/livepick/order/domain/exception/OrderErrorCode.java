package com.teamon5.livepick.order.domain.exception;

import com.msa.common.core.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum OrderErrorCode implements ErrorCode {

  INVALID_PRODUCT_SNAPSHOT("ORDER4000", HttpStatus.BAD_REQUEST,
      "상품명은 1자 이상 200자 이하, 옵션명은 200자, 요약은 255자, 이미지 URL은 1000자 이하여야 합니다."),
  INVALID_PURCHASE_SOURCE("ORDER4001", HttpStatus.BAD_REQUEST,
      "라이브·숏폼 구매는 콘텐츠 ID가 필요하고, 상품 페이지 구매는 콘텐츠 정보를 가질 수 없습니다."),
  INVALID_ORDER_ITEM_PRICE("ORDER4002", HttpStatus.BAD_REQUEST,
      "판매가는 0 이상이고 정상가 이하여야 합니다."),
  INVALID_ORDER_ITEM_QUANTITY("ORDER4003", HttpStatus.BAD_REQUEST, "주문 수량은 1 이상이어야 합니다."),
  INVALID_COUPON_DISCOUNT("ORDER4004", HttpStatus.BAD_REQUEST,
      "상품별 쿠폰 할인액은 0 이상이고 상품 주문 금액 이하여야 합니다.");

  private final String code;
  private final HttpStatus httpStatus;
  private final String message;

  OrderErrorCode(String code, HttpStatus httpStatus, String message) {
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
