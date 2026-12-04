package com.teamon5.livepick.orderevent.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Import(ProcessedEventRepositoryImpl.class)
class ProcessedEventConcurrencyTest extends MySqlIntegrationTest {

  private static final int REQUEST_COUNT = 10;
  private static final String EVENT_TYPE = "PaymentApproved";
  private static final long HOLD_MILLIS = 1_000;

  @Autowired
  private ProcessedEventRepositoryImpl processedEventRepository;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Test
  void 같은_이벤트가_동시에_여러_번_수신되면_한_번만_처리_대상이_된다() throws Exception {
    UUID eventId = UUID.randomUUID();
    List<Boolean> marked = new CopyOnWriteArrayList<>();
    List<Callable<Void>> requests = new ArrayList<>();
    for (int i = 0; i < REQUEST_COUNT; i++) {
      requests.add(() -> {
        marked.add(inTransaction(() -> processedEventRepository.markProcessed(eventId,
            EVENT_TYPE)));
        return null;
      });
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).containsOnlyNulls();
    assertThat(marked).hasSize(REQUEST_COUNT);
    assertThat(marked).filteredOn(Boolean::booleanValue).hasSize(1);
  }

  @Test
  void 먼저_선점한_처리가_롤백되면_기다리던_처리가_이벤트를_가져간다() throws Exception {
    UUID eventId = UUID.randomUUID();
    CountDownLatch firstMarked = new CountDownLatch(1);
    CountDownLatch secondWaiting = new CountDownLatch(1);
    List<Boolean> marked = new CopyOnWriteArrayList<>();
    long[] secondElapsedMillis = new long[1];

    List<Throwable> results = ConcurrentRunner.run(List.of(
        () -> {
          new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            marked.add(processedEventRepository.markProcessed(eventId, EVENT_TYPE));
            firstMarked.countDown();
            await(secondWaiting);
            sleep(HOLD_MILLIS);
            status.setRollbackOnly();
          });
          return null;
        },
        () -> {
          await(firstMarked);
          secondWaiting.countDown();
          long startedAt = System.nanoTime();
          marked.add(inTransaction(() -> processedEventRepository.markProcessed(eventId,
              EVENT_TYPE)));
          secondElapsedMillis[0] = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
          return null;
        }));

    assertThat(results).containsOnlyNulls();
    assertThat(marked).containsExactly(true, true);
    assertThat(secondElapsedMillis[0]).isGreaterThanOrEqualTo(HOLD_MILLIS / 2);
  }

  private boolean inTransaction(BooleanSupplier work) {
    return Boolean.TRUE.equals(
        new TransactionTemplate(transactionManager).execute(status -> work.getAsBoolean()));
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  private static void await(CountDownLatch latch) {
    try {
      latch.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }
}
