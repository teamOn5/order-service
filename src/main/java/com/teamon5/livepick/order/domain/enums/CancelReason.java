package com.teamon5.livepick.order.domain.enums;

// 주문 취소 요청 사유다. OrderCancelRequested·OrderCanceled의 reason 값으로 그대로 보낸다.
public enum CancelReason {
  BUYER_REQUEST,
  SELLER_REQUEST
}
