package com.teamon5.livepick.payment.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.teamon5.livepick.payment.domain.enums.PaymentTransactionStatus;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

@Import({PaymentRepositoryImpl.class, PaymentTransactionRepositoryImpl.class})
class PaymentTransactionRepositoryImplTest extends MySqlIntegrationTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 10, 5);

  @Autowired
  private PaymentRepositoryImpl paymentRepository;

  @Autowired
  private PaymentTransactionRepositoryImpl transactionRepository;

  @Test
  void 승인_거래를_저장하고_결과까지_같은_값으로_조회한다() {
    Long paymentId = savedPaymentId();
    PaymentTransaction transaction = transactionRepository.save(
        PaymentTransaction.approve(paymentId, 58_000L));

    transaction.succeed("txkey-" + UUID.randomUUID(), NOW);
    PaymentTransaction saved = transactionRepository.save(transaction);

    PaymentTransaction found = transactionRepository
        .findByTransactionUuid(saved.getTransactionUuid()).orElseThrow();
    assertThat(found).usingRecursiveComparison().isEqualTo(saved);
    assertThat(found.getStatus()).isEqualTo(PaymentTransactionStatus.SUCCEEDED);
  }

  @Test
  void 취소_거래의_대상_상품_목록을_JSON으로_저장하고_순서대로_복원한다() {
    Long paymentId = savedPaymentId();
    PaymentTransaction approve = transactionRepository.save(
        PaymentTransaction.approve(paymentId, 58_000L));
    List<UUID> items = List.of(UUID.randomUUID(), UUID.randomUUID());

    PaymentTransaction saved = transactionRepository.save(PaymentTransaction.cancel(paymentId,
        approve.getId(), 58_000L, UUID.randomUUID(), items, "구매자 취소"));

    PaymentTransaction found = transactionRepository
        .findByTransactionUuid(saved.getTransactionUuid()).orElseThrow();
    assertThat(found.getOrderItemUuids()).containsExactlyElementsOf(items);
    assertThat(found.getParentTransactionId()).isEqualTo(approve.getId());
    assertThat(found).usingRecursiveComparison().isEqualTo(saved);
  }

  @Test
  void 같은_취소_요청으로_취소_거래를_두_번_만들_수_없다() {
    Long paymentId = savedPaymentId();
    Long approveId = transactionRepository.save(
        PaymentTransaction.approve(paymentId, 58_000L)).getId();
    UUID cancelRequest = UUID.randomUUID();
    transactionRepository.save(PaymentTransaction.cancel(paymentId, approveId, 58_000L,
        cancelRequest, List.of(), null));

    assertThatThrownBy(() -> transactionRepository.save(PaymentTransaction.cancel(paymentId,
        approveId, 58_000L, cancelRequest, List.of(), null)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 취소_요청_UUID로_취소_거래를_찾는다() {
    Long paymentId = savedPaymentId();
    Long approveId = transactionRepository.save(
        PaymentTransaction.approve(paymentId, 58_000L)).getId();
    UUID cancelRequest = UUID.randomUUID();
    PaymentTransaction saved = transactionRepository.save(PaymentTransaction.cancel(paymentId,
        approveId, 58_000L, cancelRequest, List.of(), "구매자 취소 요청"));

    assertThat(transactionRepository.findByCancelRequestUuid(cancelRequest).orElseThrow())
        .usingRecursiveComparison().isEqualTo(saved);
    assertThat(transactionRepository.findByCancelRequestUuid(UUID.randomUUID())).isEmpty();
  }

  @Test
  void 결제의_성공한_승인_거래만_원_승인_거래로_찾는다() {
    Long paymentId = savedPaymentId();
    PaymentTransaction unknown = PaymentTransaction.approve(paymentId, 58_000L);
    unknown.markUnknown(null, "timeout");
    transactionRepository.save(unknown);
    PaymentTransaction approve = transactionRepository.save(
        PaymentTransaction.approve(paymentId, 58_000L));
    approve.succeed("txkey-" + UUID.randomUUID(), NOW);
    PaymentTransaction succeeded = transactionRepository.save(approve);
    PaymentTransaction cancel = PaymentTransaction.cancel(paymentId, succeeded.getId(), 58_000L,
        UUID.randomUUID(), List.of(), null);
    cancel.succeed("cancel-" + UUID.randomUUID(), NOW);
    transactionRepository.save(cancel);
    Long otherPaymentId = savedPaymentId();

    assertThat(transactionRepository.findSucceededApproval(paymentId).orElseThrow().getId())
        .isEqualTo(succeeded.getId());
    assertThat(transactionRepository.findSucceededApproval(otherPaymentId)).isEmpty();
  }

  @Test
  void 없는_결제의_거래는_저장할_수_없다() {
    assertThatThrownBy(() -> transactionRepository.save(
        PaymentTransaction.approve(Long.MAX_VALUE, 1_000L)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private Long savedPaymentId() {
    return paymentRepository.save(Payment.create(UUID.randomUUID(), UUID.randomUUID(), "니트",
        58_000L, NOW.minusMinutes(5))).getId();
  }
}
