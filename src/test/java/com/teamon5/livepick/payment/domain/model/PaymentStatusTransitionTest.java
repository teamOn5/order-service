package com.teamon5.livepick.payment.domain.model;

import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.AMOUNT;
import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.EXPIRES_AT;
import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.ORDERED_AT;
import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.PAYMENT_KEY;
import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.paymentIn;
import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.readyPayment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import java.time.LocalDateTime;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;

class PaymentStatusTransitionTest {

  private static final LocalDateTime BEFORE_EXPIRY = ORDERED_AT.plusMinutes(5);

  @Test
  void 만료_전_결제_대기에서_승인을_시작하면_처리_중이_되고_결제_키를_남긴다() {
    Payment payment = readyPayment();

    payment.startApproval(PAYMENT_KEY, AMOUNT, BEFORE_EXPIRY);

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PROCESSING);
    assertThat(payment.getPaymentKey()).isEqualTo(PAYMENT_KEY);
  }

  @Test
  void 요청_금액이_결제_금액과_다르면_상태를_바꾸지_않고_막는다() {
    Payment payment = readyPayment();

    assertErrorCode(() -> payment.startApproval(PAYMENT_KEY, AMOUNT - 1, BEFORE_EXPIRY),
        PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH);
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.READY);
    assertThat(payment.getPaymentKey()).isNull();
  }

  @Test
  void 결제_키가_비었거나_200자를_넘으면_승인을_시작할_수_없다() {
    assertErrorCode(() -> readyPayment().startApproval(" ", AMOUNT, BEFORE_EXPIRY),
        PaymentErrorCode.INVALID_PAYMENT_INFO);
    assertErrorCode(() -> readyPayment().startApproval("k".repeat(201), AMOUNT, BEFORE_EXPIRY),
        PaymentErrorCode.INVALID_PAYMENT_INFO);
  }

  @Test
  void 만료_시각이_지나면_결제_대기여도_승인을_시작할_수_없다() {
    Payment payment = readyPayment();

    assertErrorCode(() -> payment.startApproval(PAYMENT_KEY, AMOUNT, EXPIRES_AT),
        PaymentErrorCode.INVALID_PAYMENT_STATUS);
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.READY);
  }

  @Test
  void 이미_승인_중인_결제는_처리_중_오류로_막는다() {
    assertErrorCode(
        () -> paymentIn(PaymentStatus.PROCESSING).startApproval(PAYMENT_KEY, AMOUNT, BEFORE_EXPIRY),
        PaymentErrorCode.PAYMENT_IN_PROGRESS);
  }

  @ParameterizedTest
  @EnumSource(value = PaymentStatus.class, mode = Mode.EXCLUDE, names = {"READY", "PROCESSING"})
  void 결제_대기가_아니면_승인을_시작할_수_없다(PaymentStatus status) {
    assertErrorCode(() -> paymentIn(status).startApproval(PAYMENT_KEY, AMOUNT, BEFORE_EXPIRY),
        PaymentErrorCode.INVALID_PAYMENT_STATUS);
  }

  @Test
  void 처리_중인_결제가_승인되면_결제수단과_승인_시각을_남긴다() {
    Payment payment = paymentIn(PaymentStatus.PROCESSING);

    payment.approve("카드", "https://receipt.example/1", BEFORE_EXPIRY);

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.APPROVED);
    assertThat(payment.getMethod()).isEqualTo("카드");
    assertThat(payment.getReceiptUrl()).isEqualTo("https://receipt.example/1");
    assertThat(payment.getApprovedAt()).isEqualTo(BEFORE_EXPIRY);
  }

  @ParameterizedTest
  @EnumSource(value = PaymentStatus.class, mode = Mode.EXCLUDE, names = "PROCESSING")
  void 처리_중이_아니면_승인할_수_없다(PaymentStatus status) {
    assertErrorCode(() -> paymentIn(status).approve("카드", null, BEFORE_EXPIRY),
        PaymentErrorCode.INVALID_PAYMENT_STATUS);
  }

  @ParameterizedTest
  @EnumSource(value = PaymentStatus.class, names = {"READY", "PROCESSING"})
  void 결제_대기나_처리_중이면_실패로_끝내고_실패_사유를_남긴다(PaymentStatus status) {
    Payment payment = paymentIn(status);

    payment.fail("REJECT_CARD_COMPANY", "카드사에서 거절했습니다.");

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
    assertThat(payment.getFailCode()).isEqualTo("REJECT_CARD_COMPANY");
    assertThat(payment.getFailMessage()).isEqualTo("카드사에서 거절했습니다.");
  }

  @Test
  void 실패_메시지는_510자로_자르고_실패_코드가_없으면_실패로_바꿀_수_없다() {
    Payment payment = readyPayment();
    assertErrorCode(() -> payment.fail(" ", "메시지"), PaymentErrorCode.INVALID_PAYMENT_INFO);
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.READY);

    payment.fail("PAY_PROCESS_ABORTED", "가".repeat(600));

    assertThat(payment.getFailMessage()).hasSize(510);
  }

  @ParameterizedTest
  @EnumSource(value = PaymentStatus.class, mode = Mode.EXCLUDE, names = {"READY", "PROCESSING"})
  void 끝난_결제는_실패로_바꿀_수_없다(PaymentStatus status) {
    assertErrorCode(() -> paymentIn(status).fail("REJECT_CARD_COMPANY", null),
        PaymentErrorCode.INVALID_PAYMENT_STATUS);
  }

  @Test
  void 만료_시각이_지난_결제_대기는_만료된다() {
    Payment payment = readyPayment();

    payment.expire(EXPIRES_AT);

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.EXPIRED);
    assertThat(payment.getCanceledAt()).isEqualTo(EXPIRES_AT);
  }

  @Test
  void 만료_시각_전에는_만료시킬_수_없다() {
    assertErrorCode(() -> readyPayment().expire(EXPIRES_AT.minusNanos(1)),
        PaymentErrorCode.INVALID_PAYMENT_STATUS);
  }

  @ParameterizedTest
  @EnumSource(value = PaymentStatus.class, mode = Mode.EXCLUDE, names = "READY")
  void 결제_대기가_아니면_만료시킬_수_없다(PaymentStatus status) {
    assertErrorCode(() -> paymentIn(status).expire(EXPIRES_AT.plusHours(1)),
        PaymentErrorCode.INVALID_PAYMENT_STATUS);
  }

  @Test
  void 결제_대기는_환불_없이_취소된다() {
    Payment payment = readyPayment();

    payment.cancelBeforePayment(BEFORE_EXPIRY);

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CANCELED);
    assertThat(payment.getCanceledAmount()).isZero();
    assertThat(payment.getCanceledAt()).isEqualTo(BEFORE_EXPIRY);
  }

  @ParameterizedTest
  @EnumSource(value = PaymentStatus.class, mode = Mode.EXCLUDE, names = "READY")
  void 결제_대기가_아니면_결제_전_취소를_할_수_없다(PaymentStatus status) {
    assertErrorCode(() -> paymentIn(status).cancelBeforePayment(BEFORE_EXPIRY),
        PaymentErrorCode.INVALID_PAYMENT_STATUS);
  }

  @Test
  void 승인된_결제를_전체_환불하면_결제_금액_전부를_환불_금액으로_남긴다() {
    Payment payment = paymentIn(PaymentStatus.APPROVED);

    payment.completeFullRefund(BEFORE_EXPIRY);

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CANCELED);
    assertThat(payment.getCanceledAmount()).isEqualTo(AMOUNT);
    assertThat(payment.getCanceledAt()).isEqualTo(BEFORE_EXPIRY);
  }

  @ParameterizedTest
  @EnumSource(value = PaymentStatus.class, mode = Mode.EXCLUDE, names = "APPROVED")
  void 승인된_결제가_아니면_전체_환불할_수_없다(PaymentStatus status) {
    assertErrorCode(() -> paymentIn(status).completeFullRefund(BEFORE_EXPIRY),
        PaymentErrorCode.INVALID_PAYMENT_STATUS);
  }

  private static void assertErrorCode(ThrowingCallable call, PaymentErrorCode errorCode) {
    assertThatThrownBy(call)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
