package com.teamon5.livepick.order.domain.enums;

// 반품 사유다. 구매자 귀책이면 반품 배송비를 기록한다.
public enum ReturnReason {
  CHANGE_OF_MIND(true),
  SIZE_COLOR(true),
  DEFECT_SELLER(false),
  WRONG_DELIVERY(false),
  DAMAGED(false);

  private final boolean buyerFault;

  ReturnReason(boolean buyerFault) {
    this.buyerFault = buyerFault;
  }

  public boolean isBuyerFault() {
    return buyerFault;
  }
}
