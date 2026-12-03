package com.teamon5.livepick.order.domain.enums;

public enum PurchaseChannel {
  PRODUCT_PAGE,
  LIVE,
  SHORTFORM;

  public boolean requiresContent() {
    return this != PRODUCT_PAGE;
  }
}
