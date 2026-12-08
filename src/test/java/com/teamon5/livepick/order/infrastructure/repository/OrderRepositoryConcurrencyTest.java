package com.teamon5.livepick.order.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.order.domain.enums.CancelReason;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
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

@Import(OrderRepositoryImpl.class)
class OrderRepositoryConcurrencyTest extends MySqlIntegrationTest {

  private static final int REQUEST_COUNT = 10;
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 10, 0);

  @Autowired
  private OrderRepositoryImpl orderRepository;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 결제_승인과_취소_요청이_같은_주문을_동시에_바꾸면_한쪽만_반영된다() throws Exception {
    UUID orderUuid = inTransaction(() -> orderRepository.save(newOrder(UUID.randomUUID(), "idem")))
        .getOrderUuid();
    CyclicBarrier bothLoaded = new CyclicBarrier(2);
    UUID cancelRequest = UUID.randomUUID();

    List<Throwable> results = ConcurrentRunner.run(List.of(
        () -> change(orderUuid, bothLoaded, order -> order.markPaid(NOW)),
        () -> change(orderUuid, bothLoaded, order -> order.requestCancel(cancelRequest,
            CancelReason.BUYER_REQUEST))));

    assertThat(results).filteredOn(result -> result == null).hasSize(1);
    assertThat(results).filteredOn(result -> result != null).singleElement()
        .isInstanceOf(OptimisticLockingFailureException.class);
    Order found = orderRepository.findByOrderUuid(orderUuid).orElseThrow();
    assertThat(found.getVersion()).isEqualTo(1L);
    assertThat(found.getStatus()).isIn(OrderStatus.PAID, OrderStatus.CANCEL_REQUESTED);
  }

  @Test
  void 같은_멱등키로_주문이_동시에_저장되면_한_건만_남는다() throws Exception {
    UUID accountUuid = UUID.randomUUID();
    List<Callable<Void>> requests = new ArrayList<>();
    for (int i = 0; i < REQUEST_COUNT; i++) {
      requests.add(() -> {
        inTransaction(() -> orderRepository.save(newOrder(accountUuid, "same-key")));
        return null;
      });
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).filteredOn(result -> result == null).hasSize(1);
    assertThat(results).filteredOn(result -> result != null).hasSize(REQUEST_COUNT - 1)
        .allMatch(DataIntegrityViolationException.class::isInstance);
    assertThat(jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM orders WHERE account_uuid = ? AND idempotency_key = ?",
        Long.class, accountUuid.toString(), "same-key")).isEqualTo(1L);
  }

  // 두 트랜잭션이 같은 version을 읽은 뒤 저장하도록 맞춰, 늦게 저장한 쪽이 충돌하게 한다.
  private Void change(UUID orderUuid, CyclicBarrier bothLoaded, Consumer<Order> transition) {
    inTransaction(() -> {
      Order order = orderRepository.findByOrderUuid(orderUuid).orElseThrow();
      await(bothLoaded);
      transition.accept(order);
      return orderRepository.save(order);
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

  private Order newOrder(UUID accountUuid, String idempotencyKey) {
    OrderItem item = OrderItem.create(UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("상품", null, null, null), 12_000L,
        10_000L, 1, 0L);
    OrderShop shop = OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, 3_000L, "{}", null,
        List.of(item));
    Receiver receiver = new Receiver("홍길동", "010-1234-5678", "06236", "서울시 강남구", null,
        null, null);
    return Order.create(accountUuid, idempotencyKey, "ORD" + UUID.randomUUID().toString()
        .replace("-", "").substring(0, 20), OrderSource.DIRECT, null, receiver, List.of(shop),
        NOW);
  }
}
