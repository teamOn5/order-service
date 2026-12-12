package com.teamon5.livepick.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PaymentCancelServiceImplTest {

  @Test
  void 토스에는_사유_코드에_맞는_고정_문구만_보낸다() {
    assertThat(PaymentCancelServiceImpl.cancelReason("BUYER_REQUEST")).isEqualTo("구매자 취소 요청");
    assertThat(PaymentCancelServiceImpl.cancelReason("SELLER_REQUEST")).isEqualTo("판매자 취소 요청");
    assertThat(PaymentCancelServiceImpl.cancelReason("COUPON_RESERVATION_RELEASED"))
        .isEqualTo("쿠폰 예약 해제로 주문 취소");
    assertThat(PaymentCancelServiceImpl.cancelReason("USER_WITHDRAWN"))
        .isEqualTo("회원 탈퇴로 주문 취소");
    assertThat(PaymentCancelServiceImpl.cancelReason("SELLER_APPROVED_RETURN"))
        .isEqualTo("반품 승인으로 환불");
    assertThat(PaymentCancelServiceImpl.cancelReason("ADMIN")).isEqualTo("주문 취소");
    assertThat(PaymentCancelServiceImpl.cancelReason(null)).isEqualTo("주문 취소");
  }
}
