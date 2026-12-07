package com.teamon5.livepick.payment.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@Import({PaymentRepositoryImpl.class, PaymentTransactionRepositoryImpl.class})
class PaymentRepositoryImplTest extends MySqlIntegrationTest {

  private static final LocalDateTime ORDERED_AT = LocalDateTime.of(2026, 12, 7, 10, 0);
  private static final LocalDateTime APPROVED_AT = ORDERED_AT.plusMinutes(3);

  @Autowired
  private PaymentRepositoryImpl paymentRepository;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 결제를_저장하고_결제_ID와_주문_ID로_같은_값을_조회한다() {
    Payment saved = paymentRepository.save(newPayment(UUID.randomUUID()));

    assertThat(saved.getId()).isNotNull();
    assertThat(saved.getVersion()).isZero();
    assertThat(paymentRepository.findByPaymentUuid(saved.getPaymentUuid()).orElseThrow())
        .usingRecursiveComparison().isEqualTo(saved);
    assertThat(paymentRepository.findByOrderUuid(saved.getOrderUuid()).orElseThrow())
        .usingRecursiveComparison().isEqualTo(saved);
  }

  @Test
  void 승인까지_바꾼_값을_저장하면_버전이_오르고_그대로_복원된다() {
    String paymentKey = "pk-" + UUID.randomUUID();
    Payment payment = paymentRepository.save(newPayment(UUID.randomUUID()));
    payment.startApproval(paymentKey, payment.getAmount(), APPROVED_AT);
    payment = paymentRepository.save(payment);
    payment.approve("카드", "https://receipt.example/1", APPROVED_AT);

    Payment saved = paymentRepository.save(payment);

    Payment found = paymentRepository.findByPaymentUuid(saved.getPaymentUuid()).orElseThrow();
    assertThat(found).usingRecursiveComparison().isEqualTo(saved);
    assertThat(found.getStatus()).isEqualTo(PaymentStatus.APPROVED);
    assertThat(found.getPaymentKey()).isEqualTo(paymentKey);
    assertThat(found.getMethod()).isEqualTo("카드");
    assertThat(found.getReceiptUrl()).isEqualTo("https://receipt.example/1");
    assertThat(found.getApprovedAt()).isEqualTo(APPROVED_AT);
    assertThat(found.getVersion()).isEqualTo(2L);
  }

  @Test
  void 없는_결제는_빈_값을_돌려준다() {
    assertThat(paymentRepository.findByPaymentUuid(UUID.randomUUID())).isEmpty();
    assertThat(paymentRepository.findByOrderUuid(UUID.randomUUID())).isEmpty();
  }

  @Test
  void 같은_주문으로_결제를_두_번_만들_수_없다() {
    UUID orderUuid = UUID.randomUUID();
    paymentRepository.save(newPayment(orderUuid));

    assertThatThrownBy(() -> paymentRepository.save(newPayment(orderUuid)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 같은_결제_키를_두_결제에_저장할_수_없다() {
    String paymentKey = "pk-" + UUID.randomUUID();
    Payment first = paymentRepository.save(newPayment(UUID.randomUUID()));
    first.startApproval(paymentKey, first.getAmount(), APPROVED_AT);
    paymentRepository.save(first);
    Payment second = paymentRepository.save(newPayment(UUID.randomUUID()));
    second.startApproval(paymentKey, second.getAmount(), APPROVED_AT);

    assertThatThrownBy(() -> paymentRepository.save(second))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 환불_금액이_결제_금액을_넘으면_DB_제약이_막는다() {
    Payment saved = paymentRepository.save(newPayment(UUID.randomUUID()));

    assertThatThrownBy(() -> jdbcTemplate.update(
        "UPDATE payments SET canceled_amount = amount + 1 WHERE payment_uuid = ?",
        saved.getPaymentUuid().toString()))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("ck_payments_amount");
  }

  private static Payment newPayment(UUID orderUuid) {
    return Payment.create(orderUuid, UUID.randomUUID(), "울 니트 외 1건", 58_000L, ORDERED_AT);
  }

  @Test
  void 만료_시각이_지난_READY_결제만_오래된_순서로_배치_크기만큼_고른다() {
    // 다른 테스트의 데이터와 겹치지 않도록 아주 오래된 시각을 쓴다.
    LocalDateTime base = LocalDateTime.of(1971, 1, 1, 0, 0);
    Payment newer = paymentRepository.save(Payment.create(UUID.randomUUID(), UUID.randomUUID(),
        "머그", 1_000L, base.plusMinutes(2)));
    Payment oldest = paymentRepository.save(Payment.create(UUID.randomUUID(),
        UUID.randomUUID(), "머그", 1_000L, base));
    Payment middle = paymentRepository.save(Payment.create(UUID.randomUUID(),
        UUID.randomUUID(), "머그", 1_000L, base.plusMinutes(1)));
    Payment notExpired = paymentRepository.save(Payment.create(UUID.randomUUID(),
        UUID.randomUUID(), "머그", 1_000L, base.plusMinutes(10)));
    Payment processing = Payment.create(UUID.randomUUID(), UUID.randomUUID(), "머그", 1_000L,
        base.minusMinutes(1));
    processing.startApproval("pk-" + UUID.randomUUID(), 1_000L, base);
    paymentRepository.save(processing);
    LocalDateTime now = base.plusMinutes(2).plus(Payment.PAYMENT_WINDOW);

    List<UUID> all = paymentRepository.findExpiredReadyPaymentUuids(now, 10);
    List<UUID> firstTwo = paymentRepository.findExpiredReadyPaymentUuids(now, 2);

    assertThat(all).containsExactly(oldest.getPaymentUuid(), middle.getPaymentUuid(),
        newer.getPaymentUuid());
    assertThat(all).doesNotContain(notExpired.getPaymentUuid(), processing.getPaymentUuid());
    assertThat(firstTwo).containsExactly(oldest.getPaymentUuid(), middle.getPaymentUuid());
  }
}
