package com.teamon5.livepick.payment.domain.model;

import static com.teamon5.livepick.payment.domain.model.PaymentFixtures.ORDERED_AT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.payment.domain.enums.PaymentTransactionStatus;
import com.teamon5.livepick.payment.domain.enums.PaymentTransactionType;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class PaymentTransactionTest {

  private static final Long PAYMENT_ID = 1L;
  private static final Long APPROVE_TRANSACTION_ID = 10L;

  @Test
  void 승인_거래는_처리_중으로_시작하고_거래_UUID를_멱등_키로_쓴다() {
    PaymentTransaction transaction = PaymentTransaction.approve(PAYMENT_ID, 58_000L);

    assertThat(transaction.getType()).isEqualTo(PaymentTransactionType.APPROVE);
    assertThat(transaction.getStatus()).isEqualTo(PaymentTransactionStatus.PROCESSING);
    assertThat(transaction.getRequestedAmount()).isEqualTo(58_000L);
    assertThat(transaction.getIdempotencyKey())
        .isEqualTo(transaction.getTransactionUuid().toString());
    assertThat(transaction.getParentTransactionId()).isNull();
    assertThat(transaction.getCancelRequestUuid()).isNull();
  }

  @Test
  void 취소_거래는_원_승인_거래와_취소_요청_키와_대상_상품을_남기고_취소_요청_키를_멱등_키로_쓴다() {
    UUID cancelRequest = UUID.randomUUID();
    List<UUID> items = new ArrayList<>(List.of(UUID.randomUUID(), UUID.randomUUID()));

    PaymentTransaction transaction = PaymentTransaction.cancel(PAYMENT_ID, APPROVE_TRANSACTION_ID,
        58_000L, cancelRequest, items, "구매자 취소");
    items.clear();

    assertThat(transaction.getType()).isEqualTo(PaymentTransactionType.CANCEL);
    assertThat(transaction.getStatus()).isEqualTo(PaymentTransactionStatus.PROCESSING);
    assertThat(transaction.getParentTransactionId()).isEqualTo(APPROVE_TRANSACTION_ID);
    assertThat(transaction.getCancelRequestUuid()).isEqualTo(cancelRequest);
    assertThat(transaction.getIdempotencyKey()).isEqualTo(cancelRequest.toString());
    assertThat(transaction.getOrderItemUuids()).hasSize(2);
    assertThat(transaction.getCancelReason()).isEqualTo("구매자 취소");
  }

  @ParameterizedTest
  @ValueSource(longs = {0L, -1L})
  void 거래_금액이_1원_미만이면_만들_수_없다(long amount) {
    assertErrorCode(() -> PaymentTransaction.approve(PAYMENT_ID, amount),
        PaymentErrorCode.INVALID_PAYMENT_INFO);
  }

  @Test
  void 취소_사유가_255자를_넘으면_만들_수_없다() {
    assertErrorCode(() -> PaymentTransaction.cancel(PAYMENT_ID, APPROVE_TRANSACTION_ID, 1L,
            UUID.randomUUID(), List.of(), "가".repeat(256)),
        PaymentErrorCode.INVALID_PAYMENT_INFO);
  }

  @Test
  void 처리_중_거래가_성공하면_PG_거래_키와_성공_시각을_남긴다() {
    PaymentTransaction transaction = PaymentTransaction.approve(PAYMENT_ID, 1_000L);

    transaction.succeed("txkey-1", ORDERED_AT);

    assertThat(transaction.getStatus()).isEqualTo(PaymentTransactionStatus.SUCCEEDED);
    assertThat(transaction.getPgTransactionKey()).isEqualTo("txkey-1");
    assertThat(transaction.getSucceededAt()).isEqualTo(ORDERED_AT);
  }

  @Test
  void 처리_중_거래가_실패하면_HTTP_상태와_실패_사유를_남긴다() {
    PaymentTransaction transaction = PaymentTransaction.approve(PAYMENT_ID, 1_000L);

    transaction.fail(400, "REJECT_CARD_PAYMENT", "한도 초과");

    assertThat(transaction.getStatus()).isEqualTo(PaymentTransactionStatus.FAILED);
    assertThat(transaction.getHttpStatus()).isEqualTo(400);
    assertThat(transaction.getFailCode()).isEqualTo("REJECT_CARD_PAYMENT");
    assertThat(transaction.getFailMessage()).isEqualTo("한도 초과");
  }

  @Test
  void 실패_코드가_없으면_실패로_확정할_수_없다() {
    PaymentTransaction transaction = PaymentTransaction.approve(PAYMENT_ID, 1_000L);

    assertErrorCode(() -> transaction.fail(400, null, "메시지"),
        PaymentErrorCode.INVALID_PAYMENT_INFO);
    assertThat(transaction.getStatus()).isEqualTo(PaymentTransactionStatus.PROCESSING);
  }

  @Test
  void 결과를_모르면_실패_코드_없이_보정_대상으로_남긴다() {
    PaymentTransaction transaction = PaymentTransaction.approve(PAYMENT_ID, 1_000L);

    transaction.markUnknown(null, "Read timed out");

    assertThat(transaction.getStatus()).isEqualTo(PaymentTransactionStatus.UNKNOWN);
    assertThat(transaction.getFailCode()).isNull();
    assertThat(transaction.getFailMessage()).isEqualTo("Read timed out");
  }

  @Test
  void 결과를_모르는_거래는_보정에서_성공이나_실패로_확정할_수_있다() {
    PaymentTransaction succeeded = unknownTransaction();
    PaymentTransaction failed = unknownTransaction();

    succeeded.succeed("txkey-2", ORDERED_AT);
    failed.fail(404, "NOT_FOUND_PAYMENT", null);

    assertThat(succeeded.getStatus()).isEqualTo(PaymentTransactionStatus.SUCCEEDED);
    assertThat(failed.getStatus()).isEqualTo(PaymentTransactionStatus.FAILED);
  }

  @Test
  void 결과를_모르는_거래를_다시_결과_모름으로_바꿀_수_없다() {
    assertErrorCode(() -> unknownTransaction().markUnknown(null, "again"),
        PaymentErrorCode.INVALID_PAYMENT_STATUS);
  }

  @ParameterizedTest
  @EnumSource(value = PaymentTransactionStatus.class, names = {"SUCCEEDED", "FAILED"})
  void 끝난_거래는_다시_바꿀_수_없다(PaymentTransactionStatus status) {
    assertErrorCode(() -> transactionIn(status).succeed("txkey", ORDERED_AT),
        PaymentErrorCode.INVALID_PAYMENT_STATUS);
    assertErrorCode(() -> transactionIn(status).fail(400, "CODE", null),
        PaymentErrorCode.INVALID_PAYMENT_STATUS);
    assertErrorCode(() -> transactionIn(status).markUnknown(null, null),
        PaymentErrorCode.INVALID_PAYMENT_STATUS);
  }

  private static PaymentTransaction unknownTransaction() {
    return transactionIn(PaymentTransactionStatus.UNKNOWN);
  }

  private static PaymentTransaction transactionIn(PaymentTransactionStatus status) {
    UUID transactionUuid = UUID.randomUUID();
    return PaymentTransaction.restore(5L, transactionUuid, PAYMENT_ID, null,
        PaymentTransactionType.APPROVE, 1_000L, transactionUuid.toString(), null, null, null,
        status, null, null, null, null, null);
  }

  private static void assertErrorCode(ThrowingCallable call, PaymentErrorCode errorCode) {
    assertThatThrownBy(call)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
