package com.teamon5.livepick.orderevent.application.dto;

// common-event 1.4.0(common-module#21)의 AppliedCoupon과 필드가 같다.
public record AppliedCoupon(
    String issuedCouponUuid,
    String couponUuid,
    String shopUuid,
    long discountAmount
) {

}
