package com.teamon5.livepick.payment.domain.model;

import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import java.time.LocalDateTime;
import java.util.UUID;

final class PaymentFixtures {

  static final LocalDateTime ORDERED_AT = LocalDateTime.of(2026, 12, 7, 10, 0);
  static final LocalDateTime EXPIRES_AT = ORDERED_AT.plus(Payment.PAYMENT_WINDOW);
  static final UUID ACCOUNT_UUID = UUID.randomUUID();
  static final long AMOUNT = 58_000L;
  static final String PAYMENT_KEY = "tgen_20261207100500abcd";

  private PaymentFixtures() {
  }

  static Payment readyPayment() {
    return Payment.create(UUID.randomUUID(), ACCOUNT_UUID, "울 니트 외 1건", AMOUNT, ORDERED_AT);
  }

  static Payment paymentIn(PaymentStatus status) {
    String paymentKey = status == PaymentStatus.READY ? null : PAYMENT_KEY;
    return Payment.restore(1L, UUID.randomUUID(), UUID.randomUUID(), ACCOUNT_UUID, "울 니트 외 1건",
        AMOUNT, EXPIRES_AT, status, paymentKey, 0L, null, null, null, null, null, null, 0L);
  }
}
