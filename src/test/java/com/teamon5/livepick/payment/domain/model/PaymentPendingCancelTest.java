package com.teamon5.livepick.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.teamon5.livepick.payment.domain.enums.PaymentPendingCancelStatus;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentPendingCancelTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

  @Test
  void 받은_취소_요청_값을_그대로_대기_상태로_남긴다() {
    UUID cancelRequest = UUID.randomUUID();
    List<UUID> items = new ArrayList<>(List.of(UUID.randomUUID()));

    PaymentPendingCancel pendingCancel = PaymentPendingCancel.create(1L, cancelRequest, "FULL",
        items, 58_000L, "BUYER_REQUEST");
    items.clear();

    assertThat(pendingCancel.getStatus()).isEqualTo(PaymentPendingCancelStatus.WAITING);
    assertThat(pendingCancel.getCancelRequestUuid()).isEqualTo(cancelRequest);
    assertThat(pendingCancel.getOrderItemUuids()).hasSize(1);
    assertThat(pendingCancel.getRefundAmount()).isEqualTo(58_000L);
    assertThat(pendingCancel.getProcessedAt()).isNull();
  }

  @Test
  void 처리를_끝내면_DONE과_처리_시각을_남기고_다시_끝낼_수_없다() {
    PaymentPendingCancel pendingCancel = PaymentPendingCancel.create(1L, UUID.randomUUID(),
        "FULL", List.of(), 0L, null);

    pendingCancel.complete(NOW);

    assertThat(pendingCancel.getStatus()).isEqualTo(PaymentPendingCancelStatus.DONE);
    assertThat(pendingCancel.getProcessedAt()).isEqualTo(NOW);
    assertThatThrownBy(() -> pendingCancel.complete(NOW))
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.INVALID_PAYMENT_STATUS);
  }

  @Test
  void 환불_요청_금액이_음수거나_취소_유형이_없으면_만들_수_없다() {
    assertThatThrownBy(() -> PaymentPendingCancel.create(1L, UUID.randomUUID(), "FULL",
        List.of(), -1L, null))
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.INVALID_PAYMENT_INFO);
    assertThatThrownBy(() -> PaymentPendingCancel.create(1L, UUID.randomUUID(), " ",
        List.of(), 0L, null))
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.INVALID_PAYMENT_INFO);
  }
}
