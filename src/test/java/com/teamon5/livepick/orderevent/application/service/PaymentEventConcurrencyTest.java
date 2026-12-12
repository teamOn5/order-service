package com.teamon5.livepick.orderevent.application.service;

import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.FINAL_AMOUNT;
import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.approved;
import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.canceled;
import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.countEvents;
import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.expired;
import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.failed;
import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.status;
import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.order.application.service.OrderCommandService;
import com.teamon5.livepick.order.application.service.OrderCommandServiceImpl;
import com.teamon5.livepick.order.application.service.OrderPaymentServiceImpl;
import com.teamon5.livepick.order.domain.enums.CancelReason;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.order.infrastructure.repository.OrderReturnRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponQueryServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.ProcessedEventRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

@Import({PaymentEventServiceImpl.class, ProcessedEventRepositoryImpl.class,
    OrderPaymentServiceImpl.class, OrderReturnRepositoryImpl.class, OrderCommandServiceImpl.class,
    OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponQueryServiceImpl.class,
    OrderCouponRepositoryImpl.class, OrderEventPublishServiceImpl.class,
    OutboxEventRepositoryImpl.class})
class PaymentEventConcurrencyTest extends MySqlIntegrationTest {

  private static final int DELIVERY_COUNT = 10;

  @Autowired
  private PaymentEventService paymentEventService;

  @Autowired
  private OrderCommandService orderCommandService;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 같은_승인_이벤트를_동시에_여러_번_받아도_OrderPaid는_한_건만_남는다() throws Exception {
    Order order = PaymentEventFixture.saveOrder(orderCommandService, transactionManager);
    String message = approved(order, FINAL_AMOUNT);
    List<Callable<Void>> deliveries = new ArrayList<>();
    for (int i = 0; i < DELIVERY_COUNT; i++) {
      deliveries.add(() -> {
        paymentEventService.handle(message);
        return null;
      });
    }

    assertThat(ConcurrentRunner.run(deliveries)).containsOnlyNulls();

    assertThat(status(jdbcTemplate, order)).isEqualTo("PAID");
    assertThat(countEvents(jdbcTemplate, order, "OrderPaid")).isOne();
  }

  // 늦은 쪽이 낙관적 락으로 실패하면 Consumer가 다시 처리하는 것처럼 한 번 더 처리한다.
  @RepeatedTest(5)
  void 승인과_실패가_동시에_와도_한쪽_결과만_반영된다() throws Exception {
    Order order = PaymentEventFixture.saveOrder(orderCommandService, transactionManager);
    List<String> messages = List.of(approved(order, FINAL_AMOUNT), failed(order));
    List<Callable<Void>> deliveries = messages.stream()
        .<Callable<Void>>map(message -> () -> {
          paymentEventService.handle(message);
          return null;
        })
        .toList();

    List<Throwable> results = ConcurrentRunner.run(deliveries);
    for (int i = 0; i < results.size(); i++) {
      if (results.get(i) != null) {
        paymentEventService.handle(messages.get(i));
      }
    }

    long paid = countEvents(jdbcTemplate, order, "OrderPaid");
    long canceled = countEvents(jdbcTemplate, order, "OrderCanceled");
    assertThat(paid + canceled).isOne();
    assertThat(status(jdbcTemplate, order)).isEqualTo(paid == 1 ? "PAID" : "CANCELED");
  }

  @Test
  void 같은_취소_확정_이벤트를_동시에_여러_번_받아도_OrderCanceled는_한_건만_남는다()
      throws Exception {
    Order order = PaymentEventFixture.saveOrder(orderCommandService, transactionManager);
    UUID cancelRequestUuid = PaymentEventFixture.requestCancel(orderRepository,
        transactionManager, order, true, CancelReason.BUYER_REQUEST);
    String message = canceled(order, cancelRequestUuid, FINAL_AMOUNT);
    List<Callable<Void>> deliveries = new ArrayList<>();
    for (int i = 0; i < DELIVERY_COUNT; i++) {
      deliveries.add(() -> {
        paymentEventService.handle(message);
        return null;
      });
    }

    assertThat(ConcurrentRunner.run(deliveries)).containsOnlyNulls();

    assertThat(status(jdbcTemplate, order)).isEqualTo("CANCELED");
    assertThat(countEvents(jdbcTemplate, order, "OrderCanceled")).isOne();
    assertThat(jdbcTemplate.queryForObject("SELECT total_refunded_amount FROM orders"
        + " WHERE order_uuid = ?", Long.class, order.getOrderUuid().toString()))
        .isEqualTo(FINAL_AMOUNT);
  }

  // 결제 전 취소 요청 중에 결제가 만료되면 두 결과가 겹칠 수 있다. 늦은 쪽은 한 번 더 처리한다.
  @RepeatedTest(5)
  void 만료와_취소_확정이_동시에_와도_OrderCanceled는_한_건만_남는다() throws Exception {
    Order order = PaymentEventFixture.saveOrder(orderCommandService, transactionManager);
    UUID cancelRequestUuid = PaymentEventFixture.requestCancel(orderRepository,
        transactionManager, order, false, CancelReason.BUYER_REQUEST);
    List<String> messages = List.of(expired(order), canceled(order, cancelRequestUuid, 0L));
    List<Callable<Void>> deliveries = messages.stream()
        .<Callable<Void>>map(message -> () -> {
          paymentEventService.handle(message);
          return null;
        })
        .toList();

    List<Throwable> results = ConcurrentRunner.run(deliveries);
    for (int i = 0; i < results.size(); i++) {
      if (results.get(i) != null) {
        paymentEventService.handle(messages.get(i));
      }
    }

    assertThat(status(jdbcTemplate, order)).isEqualTo("CANCELED");
    assertThat(countEvents(jdbcTemplate, order, "OrderCanceled")).isOne();
  }
}
