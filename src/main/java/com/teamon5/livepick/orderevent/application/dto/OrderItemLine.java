package com.teamon5.livepick.orderevent.application.dto;

// common-event 1.4.0(common-module#21)의 OrderItemLine과 필드가 같다.
public record OrderItemLine(
    String orderItemUuid,
    String shopUuid,
    String productUuid,
    String optionCombinationUuid,
    int quantity,
    long saleUnitPrice,
    long lineAmount,
    long couponDiscountAmount,
    String purchaseChannel,
    String sourceContentUuid,
    String cartItemUuid
) {

}
