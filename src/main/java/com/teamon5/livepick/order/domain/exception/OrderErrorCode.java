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
      "상품별 쿠폰 할인액은 0 이상이고 상품 주문 금액 이하여야 합니다."),
  INVALID_SHOP_SNAPSHOT("ORDER4005", HttpStatus.BAD_REQUEST,
      "쇼핑몰명은 1자 이상 100자 이하, 이미지 URL은 1000자, 배송 요청사항은 255자 이하여야 합니다."),
  INVALID_DELIVERY_FEE("ORDER4006", HttpStatus.BAD_REQUEST, "배송비는 0 이상이어야 합니다."),
  EMPTY_ORDER_ITEMS("ORDER4007", HttpStatus.BAD_REQUEST, "주문할 상품이 없습니다."),
  INVALID_ORDERER_INFO("ORDER4008", HttpStatus.BAD_REQUEST,
      "주문자·수령인 이름은 50자, 연락처는 20자, 우편번호는 10자 이하여야 하고, 주소는 255자, 배송지 별칭은 20자 이하여야 합니다."),
  INVALID_IDEMPOTENCY_KEY("ORDER4009", HttpStatus.BAD_REQUEST, "Idempotency-Key는 1~100자여야 합니다."),
  DUPLICATE_ORDER_SHOP("ORDER40010", HttpStatus.BAD_REQUEST, "같은 쇼핑몰이 주문에 중복될 수 없습니다."),
  INVALID_CART_ITEM("ORDER40011", HttpStatus.BAD_REQUEST,
      "장바구니 주문은 모든 상품에 장바구니 항목이 있어야 하고, 바로 구매는 장바구니 항목을 가질 수 없습니다."),
  INVALID_ORDER_AMOUNT("ORDER40012", HttpStatus.BAD_REQUEST, "주문 금액이 허용 범위를 넘었습니다."),
  INVALID_ORDER_SEARCH_PERIOD("ORDER40013", HttpStatus.BAD_REQUEST,
      "조회 시작일은 종료일보다 늦을 수 없습니다."),
  PRODUCT_SHOP_MISMATCH("ORDER40014", HttpStatus.BAD_REQUEST, "요청한 쇼핑몰의 상품이 아닌 상품이 있습니다."),
  ADDRESS_NOT_FOUND("ORDER40015", HttpStatus.BAD_REQUEST, "배송지를 찾을 수 없습니다."),
  DUPLICATE_ORDER_ITEM("ORDER40016", HttpStatus.BAD_REQUEST, "같은 상품 옵션을 한 주문에 두 번 담을 수 없습니다."),
  INVALID_SHIPMENT_INFO("ORDER40017", HttpStatus.BAD_REQUEST,
      "택배사(50자 이하)와 송장번호(100자 이하)를 입력해야 합니다."),
  UNSUPPORTED_DELIVERY_STATUS("ORDER40018", HttpStatus.BAD_REQUEST,
      "판매자는 배송 중(IN_DELIVERY)과 배송 완료(DELIVERED)로만 바꿀 수 있습니다."),
  INVALID_RETURN_REQUEST("ORDER40019", HttpStatus.BAD_REQUEST,
      "반품 사유와 회수 방법이 필요하고, 상세 사유는 500자, 기사 메시지는 100자, 거절 사유는 1자 이상 255자 이하여야 합니다."),
  ORDER_NOT_FOUND("ORDER4040", HttpStatus.NOT_FOUND, "주문을 찾을 수 없습니다."),
  RETURN_NOT_FOUND("ORDER4041", HttpStatus.NOT_FOUND, "반품 신청을 찾을 수 없습니다."),
  INVALID_ORDER_STATUS_TRANSITION("ORDER4090", HttpStatus.CONFLICT, "현재 주문 상태에서 처리할 수 없습니다."),
  CANCEL_REQUEST_MISMATCH("ORDER4091", HttpStatus.CONFLICT, "진행 중인 취소 요청과 일치하지 않습니다."),
  OUT_OF_STOCK("ORDER4092", HttpStatus.CONFLICT, "재고가 부족한 상품이 있습니다."),
  SHOP_NOT_ORDERABLE("ORDER4093", HttpStatus.CONFLICT, "지금 주문할 수 없는 쇼핑몰이 있습니다."),
  PRODUCT_NOT_ORDERABLE("ORDER4094", HttpStatus.CONFLICT, "판매 중이 아니거나 없는 상품이 있습니다."),
  CANCEL_ALREADY_REQUESTED("ORDER4095", HttpStatus.CONFLICT, "이미 취소 요청이 진행 중인 주문입니다."),
  DELIVERY_ALREADY_STARTED("ORDER4096", HttpStatus.CONFLICT, "배송이 시작된 주문은 취소를 요청할 수 없습니다."),
  MULTI_SHOP_ORDER_CANCEL_NOT_SUPPORTED("ORDER4097", HttpStatus.CONFLICT,
      "여러 쇼핑몰 상품이 함께 있는 주문은 판매자가 취소할 수 없습니다."),
  INVALID_DELIVERY_STATUS_TRANSITION("ORDER4098", HttpStatus.CONFLICT,
      "현재 배송 상태에서 변경할 수 없습니다."),
  DELIVERY_ALREADY_UPDATED("ORDER4099", HttpStatus.CONFLICT, "이미 같은 배송 정보로 반영되어 있습니다."),
  DELIVERY_NOT_COMPLETED("ORDER40910", HttpStatus.CONFLICT, "배송이 모두 완료된 주문만 구매 확정할 수 있습니다."),
  RETURN_NOT_AVAILABLE("ORDER40911", HttpStatus.CONFLICT,
      "배송이 완료되고 구매 확정 전인 주문만 반품을 신청할 수 있습니다."),
  MULTI_SHOP_ORDER_RETURN_NOT_SUPPORTED("ORDER40912", HttpStatus.CONFLICT,
      "여러 쇼핑몰 상품이 함께 있는 주문은 아직 반품할 수 없습니다."),
  INVALID_RETURN_STATUS_TRANSITION("ORDER40913", HttpStatus.CONFLICT,
      "현재 반품 상태에서 처리할 수 없습니다.");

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
