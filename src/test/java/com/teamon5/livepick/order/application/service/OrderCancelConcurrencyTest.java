package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.FINAL_AMOUNT;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.orderRow;
import static org.assertj.core.api.Assertions.assertThat;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventJson;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.order.infrastructure.repository.OrderReturnRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponQueryServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.dto.PaymentApprovedEvent;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.application.service.PaymentEventService;
import com.teamon5.livepick.orderevent.application.service.PaymentEventServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.ProcessedEventRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.Instant;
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

@Import({OrderCancelServiceImpl.class, OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponQueryServiceImpl.class,
    OrderCouponRepositoryImpl.class, OrderEventPublishServiceImpl.class,
    OutboxEventRepositoryImpl.class, OrderPaymentServiceImpl.class, OrderReturnRepositoryImpl.class,
    PaymentEventServiceImpl.class, ProcessedEventRepositoryImpl.class})
class OrderCancelConcurrencyTest extends MySqlIntegrationTest {

  private static final int REQUEST_COUNT = 10;

  @Autowired
  private OrderCancelService cancelService;

  @Autowired
  private OrderCommandService commandService;

  @Autowired
  private PaymentEventService paymentEventService;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 취소_요청을_연타해도_한_번만_접수되고_나머지는_409다() throws Exception {
    Order order = OrderCancelFixture.saveOrder(commandService, transactionManager);
    List<Callable<Object>> requests = new ArrayList<>();
    for (int i = 0; i < REQUEST_COUNT; i++) {
      requests.add(() -> cancelService.requestCancel(order.getAccountUuid(),
          order.getOrderUuid(), null));
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).filteredOn(result -> result == null).hasSize(1);
    assertThat(results).filteredOn(result -> result != null)
        .hasSize(REQUEST_COUNT - 1)
        .allSatisfy(result -> assertThat(result).isInstanceOf(BusinessException.class)
            .extracting("errorCode").isEqualTo(OrderErrorCode.CANCEL_ALREADY_REQUESTED));
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isOne();
  }

  @Test
  void 판매자_취소를_연타해도_한_번만_접수된다() throws Exception {
    Order order = paidOrder();
    OrderShop shop = order.getShops().get(0);
    List<Callable<Object>> requests = new ArrayList<>();
    for (int i = 0; i < REQUEST_COUNT; i++) {
      requests.add(() -> cancelService.requestSellerCancel(shop.getShopUuid(),
          shop.getOrderShopUuid(), "재고 소진"));
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).filteredOn(result -> result == null).hasSize(1);
    assertThat(results).filteredOn(result -> result != null)
        .hasSize(REQUEST_COUNT - 1)
        .allSatisfy(result -> assertThat(result).isInstanceOf(BusinessException.class)
            .extracting("errorCode").isEqualTo(OrderErrorCode.CANCEL_ALREADY_REQUESTED));
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isOne();
  }

  @RepeatedTest(5)
  void 구매자와_판매자가_동시에_취소해도_한쪽만_접수된다() throws Exception {
    Order order = paidOrder();
    OrderShop shop = order.getShops().get(0);
    List<Callable<Object>> requests = List.of(
        () -> cancelService.requestCancel(order.getAccountUuid(), order.getOrderUuid(), null),
        () -> cancelService.requestSellerCancel(shop.getShopUuid(), shop.getOrderShopUuid(),
            "재고 소진"));

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).filteredOn(result -> result == null).hasSize(1);
    assertThat(results).filteredOn(result -> result != null).singleElement()
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode").isEqualTo(OrderErrorCode.CANCEL_ALREADY_REQUESTED);
    assertThat(orderRow(jdbcTemplate, order))
        .containsEntry("status", "CANCEL_REQUESTED")
        .containsEntry("status_before_cancel", "PAID");
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isOne();
  }

  private Order paidOrder() {
    return OrderCancelFixture.markPaid(orderRepository, transactionManager,
        OrderCancelFixture.saveOrder(commandService, transactionManager));
  }

  // 결제 승인 쪽은 낙관적 락으로 실패하면 Consumer가 다시 처리하는 것처럼 한 번 더 처리한다.
  @RepeatedTest(5)
  void 결제_승인과_취소_요청이_동시에_와도_둘_다_반영된다() throws Exception {
    Order order = OrderCancelFixture.saveOrder(commandService, transactionManager);
    String approved = EventJson.toJson(EventEnvelope.of(new PaymentApprovedEvent(
        UUID.randomUUID().toString(), order.getOrderUuid().toString(), FINAL_AMOUNT, "CARD",
        Instant.now())));
    List<Callable<Object>> requests = List.of(
        () -> cancelService.requestCancel(order.getAccountUuid(), order.getOrderUuid(), null),
        () -> {
          paymentEventService.handle(approved);
          return null;
        });

    List<Throwable> results = ConcurrentRunner.run(requests);
    if (results.get(1) != null) {
      paymentEventService.handle(approved);
    }

    assertThat(results.get(0)).isNull();
    assertThat(orderRow(jdbcTemplate, order))
        .containsEntry("status", "CANCEL_REQUESTED")
        .containsEntry("status_before_cancel", "PAID");
    assertThat(orderRow(jdbcTemplate, order).get("paid_at")).isNotNull();
    assertThat(countEvents(jdbcTemplate, order, "OrderPaid")).isOne();
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isOne();
  }
}
