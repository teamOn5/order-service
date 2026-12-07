package com.teamon5.livepick.payment.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Import({PaymentRepositoryImpl.class, PaymentTransactionRepositoryImpl.class})
class PaymentRepositoryConcurrencyTest extends MySqlIntegrationTest {

  private static final int REQUEST_COUNT = 10;
  private static final LocalDateTime ORDERED_AT = LocalDateTime.of(2026, 12, 7, 10, 0);

  @Autowired
  private PaymentRepositoryImpl paymentRepository;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 승인_시작과_만료가_같은_결제를_동시에_바꾸면_한쪽만_반영된다() throws Exception {
    Payment payment = inTransaction(() -> paymentRepository.save(newPayment(UUID.randomUUID())));
    UUID paymentUuid = payment.getPaymentUuid();
    LocalDateTime expiresAt = payment.getExpiresAt();
    CyclicBarrier bothLoaded = new CyclicBarrier(2);

    List<Throwable> results = ConcurrentRunner.run(List.of(
        () -> change(paymentUuid, bothLoaded, loaded -> loaded.startApproval("pk-" + paymentUuid,
            loaded.getAmount(), expiresAt.minusSeconds(1))),
        () -> change(paymentUuid, bothLoaded, loaded -> loaded.expire(expiresAt))));

    assertThat(results).filteredOn(result -> result == null).hasSize(1);
    assertThat(results).filteredOn(result -> result != null).singleElement()
        .isInstanceOf(OptimisticLockingFailureException.class);
    Payment found = paymentRepository.findByPaymentUuid(paymentUuid).orElseThrow();
    assertThat(found.getVersion()).isEqualTo(1L);
    assertThat(found.getStatus()).isIn(PaymentStatus.PROCESSING, PaymentStatus.EXPIRED);
  }

  @Test
  void 같은_주문의_결제가_동시에_저장되면_한_건만_남는다() throws Exception {
    UUID orderUuid = UUID.randomUUID();
    List<Callable<Void>> requests = new ArrayList<>();
    for (int i = 0; i < REQUEST_COUNT; i++) {
      requests.add(() -> {
        inTransaction(() -> paymentRepository.save(newPayment(orderUuid)));
        return null;
      });
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).filteredOn(result -> result == null).hasSize(1);
    assertThat(results).filteredOn(result -> result != null).hasSize(REQUEST_COUNT - 1)
        .allMatch(DataIntegrityViolationException.class::isInstance);
    assertThat(jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM payments WHERE order_uuid = ?", Long.class,
        orderUuid.toString())).isEqualTo(1L);
  }

  // 두 트랜잭션이 같은 version을 읽은 뒤 저장하도록 맞춰, 늦게 저장한 쪽이 충돌하게 한다.
  private Void change(UUID paymentUuid, CyclicBarrier bothLoaded, Consumer<Payment> transition) {
    inTransaction(() -> {
      Payment payment = paymentRepository.findByPaymentUuid(paymentUuid).orElseThrow();
      await(bothLoaded);
      transition.accept(payment);
      return paymentRepository.save(payment);
    });
    return null;
  }

  private <T> T inTransaction(Supplier<T> work) {
    return new TransactionTemplate(transactionManager).execute(status -> work.get());
  }

  private static void await(CyclicBarrier barrier) {
    try {
      barrier.await(10, TimeUnit.SECONDS);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private static Payment newPayment(UUID orderUuid) {
    return Payment.create(orderUuid, UUID.randomUUID(), "울 니트 외 1건", 58_000L, ORDERED_AT);
  }
}
