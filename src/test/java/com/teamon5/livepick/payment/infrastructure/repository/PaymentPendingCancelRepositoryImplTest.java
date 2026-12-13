package com.teamon5.livepick.payment.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.teamon5.livepick.payment.domain.enums.PaymentPendingCancelStatus;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.model.PaymentPendingCancel;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

@Import({PaymentRepositoryImpl.class, PaymentPendingCancelRepositoryImpl.class})
class PaymentPendingCancelRepositoryImplTest extends MySqlIntegrationTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

  @Autowired
  private PaymentRepositoryImpl paymentRepository;

  @Autowired
  private PaymentPendingCancelRepositoryImpl pendingCancelRepository;

  @Test
  void 대기_요청을_저장하고_같은_값으로_복원한다() {
    List<UUID> items = List.of(UUID.randomUUID(), UUID.randomUUID());
    PaymentPendingCancel saved = pendingCancelRepository.save(PaymentPendingCancel.create(
        processingPayment().getId(), UUID.randomUUID(), "FULL", items, 58_000L,
        "BUYER_REQUEST"));

    PaymentPendingCancel found = pendingCancelRepository.findById(saved.getId()).orElseThrow();

    assertThat(found).usingRecursiveComparison().isEqualTo(saved);
    assertThat(found.getOrderItemUuids()).containsExactlyElementsOf(items);
    assertThat(found.getVersion()).isZero();
    assertThat(pendingCancelRepository.existsByCancelRequestUuid(saved.getCancelRequestUuid()))
        .isTrue();
    assertThat(pendingCancelRepository.existsByCancelRequestUuid(UUID.randomUUID())).isFalse();
  }

  @Test
  void 같은_취소_요청은_두_번_저장할_수_없다() {
    Long paymentId = processingPayment().getId();
    UUID cancelRequest = UUID.randomUUID();
    pendingCancelRepository.save(PaymentPendingCancel.create(paymentId, cancelRequest, "FULL",
        List.of(), 0L, null));

    assertThatThrownBy(() -> pendingCancelRepository.save(PaymentPendingCancel.create(
        paymentId, cancelRequest, "FULL", List.of(), 0L, null)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 다른_곳에서_먼저_처리한_대기_요청을_저장하면_버전_충돌이_난다() {
    PaymentPendingCancel saved = pendingCancelRepository.save(PaymentPendingCancel.create(
        processingPayment().getId(), UUID.randomUUID(), "FULL", List.of(), 0L, null));
    PaymentPendingCancel first = pendingCancelRepository.findById(saved.getId()).orElseThrow();
    PaymentPendingCancel second = pendingCancelRepository.findById(saved.getId()).orElseThrow();
    first.complete(NOW);
    pendingCancelRepository.save(first);
    second.complete(NOW);

    assertThatThrownBy(() -> pendingCancelRepository.save(second))
        .isInstanceOf(OptimisticLockingFailureException.class);
    assertThat(pendingCancelRepository.findById(saved.getId()).orElseThrow().getStatus())
        .isEqualTo(PaymentPendingCancelStatus.DONE);
  }

  @Test
  void 승인이_끝난_결제의_대기_요청만_먼저_받은_순서로_고른다() {
    Payment stillProcessing = processingPayment();
    Payment approved = settle(processingPayment(), true);
    Payment failed = settle(processingPayment(), false);
    PaymentPendingCancel waitingOnProcessing = save(stillProcessing);
    PaymentPendingCancel first = save(approved);
    PaymentPendingCancel second = save(failed);
    PaymentPendingCancel done = save(settle(processingPayment(), true));
    done.complete(NOW);
    pendingCancelRepository.save(done);

    List<Long> ids = pendingCancelRepository.findWaitingIdsOfSettledPayments(Integer.MAX_VALUE);

    assertThat(ids).containsSubsequence(first.getId(), second.getId());
    assertThat(ids).doesNotContain(waitingOnProcessing.getId(), done.getId());
  }

  private PaymentPendingCancel save(Payment payment) {
    return pendingCancelRepository.save(PaymentPendingCancel.create(payment.getId(),
        UUID.randomUUID(), "FULL", List.of(), 0L, null));
  }

  private Payment processingPayment() {
    Payment payment = Payment.create(UUID.randomUUID(), UUID.randomUUID(), "머그", 58_000L,
        NOW.minusMinutes(1));
    payment.startApproval("pk-" + UUID.randomUUID(), 58_000L, NOW);
    return paymentRepository.save(payment);
  }

  private Payment settle(Payment payment, boolean approved) {
    if (approved) {
      payment.approve("카드", "https://receipt", NOW);
    } else {
      payment.fail("REJECT_CARD_PAYMENT", "한도 초과");
    }
    return paymentRepository.save(payment);
  }
}
