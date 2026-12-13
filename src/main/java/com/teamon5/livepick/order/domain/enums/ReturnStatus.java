package com.teamon5.livepick.order.domain.enums;

// 반품 신청 상태다. 거절되면 그 신청은 끝나고, 다시 신청하면 새 반품이 생긴다.
public enum ReturnStatus {
  REQUESTED,
  APPROVED,
  REJECTED,
  COMPLETED
}
