package com.teamon5.livepick.ordercoupon.infrastructure.client.coupon;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.ordercoupon.application.client.dto.CouponQuote;
import com.teamon5.livepick.ordercoupon.domain.exception.OrderCouponErrorCode;
import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

// coupon-service UserCouponReservationResponse 형식이다. status는 사용자 쿠폰 상태(RESERVED)다.
public record CouponReserveResponse(UUID userCouponId, String status, BigDecimal discountAmount,
    LocalDateTime reservedAt) {

  private static final String UNKNOWN_COUPON_NAME = "쿠폰";

  // 쿠폰 연동 테스트용 임시 변경: 예약 응답에는 쿠폰 ID·이름·할인 정책이 없다.
  // 쿠폰 ID는 회원 쿠폰 ID로, 이름은 "쿠폰"으로, 정책은 할인액만큼의 정액(최소 주문금액 0)으로 채운다.
  // coupon-service가 쿠폰 정보를 내려주면 실제 값으로 바꾼다.
  CouponQuote toQuote(UUID userCouponUuid) {
    long discount = discountAmount.longValueExact();
    if (discount <= 0) {
      throw new BusinessException(OrderCouponErrorCode.COUPON_NOT_APPLICABLE);
    }
    return new CouponQuote(userCouponUuid, userCouponUuid, UNKNOWN_COUPON_NAME, null,
        DiscountPolicy.fixed(discount, 0L), discount);
  }
}
