package com.teamon5.livepick.order.domain.enums;

// 주문 취소 요청 사유다. OrderCancelRequested·OrderCanceled의 reason 값으로 그대로 보낸다.
public enum CancelReason {
  BUYER_REQUEST,
  SELLER_REQUEST,
  // 결제가 끝났을 때 쿠폰 예약이 이미 해제돼 있어 할인 근거가 사라진 주문이다.
  COUPON_RESERVATION_RELEASED,
  // 재고 예약이 만료돼 상품이 재고 확정을 거절한 결제 완료 주문이다.
  INVENTORY_RESERVATION_RELEASED,
  // 탈퇴한 회원의 결제 전 주문이다.
  USER_WITHDRAWN,
  // 판매자가 반품을 승인해 결제액 전부를 환불하는 주문이다.
  SELLER_APPROVED_RETURN
}
