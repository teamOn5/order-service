package com.teamon5.livepick.payment.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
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
}
