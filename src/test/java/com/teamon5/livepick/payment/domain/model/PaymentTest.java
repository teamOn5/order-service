package com.teamon5.livepick.payment.domain.model;

import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.ACCOUNT_UUID;
import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.AMOUNT;
import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.EXPIRES_AT;
import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.ORDERED_AT;
import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.PAYMENT_KEY;
import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.paymentIn;
import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.readyPayment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PaymentTest {

  @Test
  void 주문_값으로_만들면_결제_대기이고_주문_시각부터_15분_뒤에_만료된다() {
    UUID orderUuid = UUID.randomUUID();

    Payment payment = Payment.create(orderUuid, ACCOUNT_UUID, "울 니트 외 1건", AMOUNT, ORDERED_AT);

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.READY);
    assertThat(payment.getPaymentUuid()).isNotNull();
    assertThat(payment.getOrderUuid()).isEqualTo(orderUuid);
    assertThat(payment.getAccountUuid()).isEqualTo(ACCOUNT_UUID);
    assertThat(payment.getAmount()).isEqualTo(AMOUNT);
    assertThat(payment.getCanceledAmount()).isZero();
    assertThat(payment.getExpiresAt()).isEqualTo(ORDERED_AT.plusMinutes(15));
    assertThat(payment.getPaymentKey()).isNull();
  }

  @ParameterizedTest
  @ValueSource(longs = {0L, -1L})
  void 결제_금액이_1원_미만이면_만들_수_없다(long amount) {
    assertErrorCode(
        () -> Payment.create(UUID.randomUUID(), ACCOUNT_UUID, "니트", amount, ORDERED_AT),
        PaymentErrorCode.INVALID_PAYMENT_INFO);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"  "})
  void 주문명이_비어_있으면_만들_수_없다(String orderName) {
    assertErrorCode(
        () -> Payment.create(UUID.randomUUID(), ACCOUNT_UUID, orderName, AMOUNT, ORDERED_AT),
        PaymentErrorCode.INVALID_PAYMENT_INFO);
  }

  @Test
  void 주문명은_100자까지_허용한다() {
    assertThatCode(() -> Payment.create(UUID.randomUUID(), ACCOUNT_UUID, "가".repeat(100), AMOUNT,
        ORDERED_AT)).doesNotThrowAnyException();
    assertErrorCode(() -> Payment.create(UUID.randomUUID(), ACCOUNT_UUID, "가".repeat(101), AMOUNT,
        ORDERED_AT), PaymentErrorCode.INVALID_PAYMENT_INFO);
  }

  @Test
  void 만료_시각_직전까지는_만료되지_않고_만료_시각부터_만료로_본다() {
    Payment payment = readyPayment();

    assertThat(payment.isExpiredAt(EXPIRES_AT.minusNanos(1))).isFalse();
    assertThat(payment.isExpiredAt(EXPIRES_AT)).isTrue();
  }

  @Test
  void 본인_결제가_아니면_없는_결제로_막는다() {
    Payment payment = readyPayment();

    assertThatCode(() -> payment.verifyOwner(ACCOUNT_UUID)).doesNotThrowAnyException();
    assertErrorCode(() -> payment.verifyOwner(UUID.randomUUID()),
        PaymentErrorCode.PAYMENT_NOT_FOUND);
  }

  @Test
  void 같은_결제_키로_승인된_결제인지_확인한다() {
    Payment approved = paymentIn(PaymentStatus.APPROVED);

    assertThat(approved.isApprovedWith(PAYMENT_KEY)).isTrue();
    assertThat(approved.isApprovedWith("other-key")).isFalse();
    assertThat(paymentIn(PaymentStatus.PROCESSING).isApprovedWith(PAYMENT_KEY)).isFalse();
  }

  @Test
  void 남은_금액은_결제_금액에서_환불한_금액을_뺀_값이다() {
    Payment payment = paymentIn(PaymentStatus.APPROVED);
    assertThat(payment.remainingAmount()).isEqualTo(AMOUNT);

    payment.completeFullRefund(ORDERED_AT.plusDays(1));

    assertThat(payment.remainingAmount()).isZero();
  }

  private static void assertErrorCode(ThrowingCallable call, PaymentErrorCode errorCode) {
    assertThatThrownBy(call)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
