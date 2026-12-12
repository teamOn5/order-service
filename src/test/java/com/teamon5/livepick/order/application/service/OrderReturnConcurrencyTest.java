package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.orderRow;
import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.order.application.dto.OrderReturnCommand;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.PickupMethod;
import com.teamon5.livepick.order.domain.enums.ReturnReason;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.order.infrastructure.repository.OrderReturnRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

@Import({OrderReturnServiceImpl.class, OrderReturnRepositoryImpl.class,
    OrderCompleteServiceImpl.class, OrderDeliveryServiceImpl.class,
    OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderReturnConcurrencyTest extends MySqlIntegrationTest {

  private static final int REQUEST_COUNT = 5;

  @Autowired
  private OrderReturnService returnService;

  @Autowired
  private OrderCompleteService completeService;

  @Autowired
  private OrderDeliveryService deliveryService;

  @Autowired
  private OrderCommandService commandService;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 반품_신청을_연타해도_신청은_한_건만_남는다() throws Exception {
    Order order = deliveredOrder();
    List<Callable<Object>> requests = new ArrayList<>();
    for (int i = 0; i < REQUEST_COUNT; i++) {
      requests.add(() -> returnService.requestReturn(order.getAccountUuid(),
          order.getOrderUuid(), command(order)));
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results.stream().filter(Objects::isNull)).hasSize(1);
    assertThat(countReturns(order)).isOne();
    assertThat(shopDeliveryStatus(order)).isEqualTo("RETURN_REQUESTED");
  }

  // 구매 확정과 반품 신청이 겹치면 한쪽만 반영된다. 확정되면 반품이 없고, 반품되면 확정되지 않는다.
  @RepeatedTest(5)
  void 구매_확정과_반품_신청이_동시에_와도_한쪽만_반영된다() throws Exception {
    Order order = deliveredOrder();
    List<Callable<Object>> requests = List.of(
        () -> completeService.confirm(order.getAccountUuid(), order.getOrderUuid()),
        () -> returnService.requestReturn(order.getAccountUuid(), order.getOrderUuid(),
            command(order)));

    ConcurrentRunner.run(requests);

    String status = (String) orderRow(jdbcTemplate, order).get("status");
    if ("COMPLETED".equals(status)) {
      assertThat(countReturns(order)).isZero();
      assertThat(shopDeliveryStatus(order)).isEqualTo("DELIVERED");
    } else {
      assertThat(status).isEqualTo("PAID");
      assertThat(countReturns(order)).isOne();
      assertThat(shopDeliveryStatus(order)).isEqualTo("RETURN_REQUESTED");
    }
  }

  // 자동 확정 대상 조회 뒤 반품이 먼저 반영되면 자동 확정은 그 주문을 건너뛴다.
  @RepeatedTest(5)
  void 자동_확정과_반품_신청이_동시에_와도_한쪽만_반영된다() throws Exception {
    Order order = deliveredOrder();
    LocalDateTime deliveredBefore = LocalDateTime.now().plusMinutes(1);
    List<Callable<Object>> requests = List.of(
        () -> completeService.autoComplete(deliveredBefore, 100),
        () -> returnService.requestReturn(order.getAccountUuid(), order.getOrderUuid(),
            command(order)));

    ConcurrentRunner.run(requests);

    String status = (String) orderRow(jdbcTemplate, order).get("status");
    assertThat(countReturns(order)).isEqualTo("COMPLETED".equals(status) ? 0 : 1);
  }

  // 같은 반품을 승인과 거절이 동시에 처리하면 주문 version 충돌로 한쪽만 반영된다.
  @RepeatedTest(5)
  void 승인과_거절이_동시에_와도_한쪽만_반영된다() throws Exception {
    Order order = deliveredOrder();
    returnService.requestReturn(order.getAccountUuid(), order.getOrderUuid(), command(order));
    OrderShop shop = order.getShops().get(0);
    List<Callable<Object>> requests = List.of(
        () -> returnService.approveReturn(shop.getShopUuid(), shop.getOrderShopUuid()),
        () -> returnService.rejectReturn(shop.getShopUuid(), shop.getOrderShopUuid(), "사유"));

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results.stream().filter(Objects::isNull)).hasSize(1);
    String returnStatus = jdbcTemplate.queryForObject(
        "SELECT status FROM order_returns WHERE order_uuid = ?", String.class,
        order.getOrderUuid().toString());
    String status = (String) orderRow(jdbcTemplate, order).get("status");
    long events = countEvents(jdbcTemplate, order, "OrderCancelRequested");
    if ("APPROVED".equals(returnStatus)) {
      assertThat(status).isEqualTo("CANCEL_REQUESTED");
      assertThat(shopDeliveryStatus(order)).isEqualTo("RETURN_REQUESTED");
      assertThat(events).isOne();
    } else {
      assertThat(returnStatus).isEqualTo("REJECTED");
      assertThat(status).isEqualTo("PAID");
      assertThat(shopDeliveryStatus(order)).isEqualTo("DELIVERED");
      assertThat(events).isZero();
    }
  }

  @Test
  void 승인을_연타해도_환불_요청은_한_번만_나간다() throws Exception {
    Order order = deliveredOrder();
    returnService.requestReturn(order.getAccountUuid(), order.getOrderUuid(), command(order));
    OrderShop shop = order.getShops().get(0);
    List<Callable<Object>> requests = new ArrayList<>();
    for (int i = 0; i < REQUEST_COUNT; i++) {
      requests.add(() -> returnService.approveReturn(shop.getShopUuid(),
          shop.getOrderShopUuid()));
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results.stream().filter(Objects::isNull)).hasSize(1);
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isOne();
  }

  private Order deliveredOrder() {
    Order order = OrderCancelFixture.markPaid(orderRepository, transactionManager,
        OrderCancelFixture.saveOrder(commandService, transactionManager, 1));
    OrderShop shop = order.getShops().get(0);
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.IN_DELIVERY, "CJ", "1234");
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.DELIVERED, null, null);
    return order;
  }

  private static OrderReturnCommand command(Order order) {
    return new OrderReturnCommand(order.getShops().get(0).getOrderShopUuid(),
        ReturnReason.DEFECT_SELLER, null, PickupMethod.SELF_SEND, null);
  }

  private long countReturns(Order order) {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM order_returns WHERE order_uuid = ?",
        Long.class, order.getOrderUuid().toString());
  }

  private String shopDeliveryStatus(Order order) {
    return jdbcTemplate.queryForObject("SELECT delivery_status FROM order_shops"
            + " WHERE order_shop_uuid = ?", String.class,
        order.getShops().get(0).getOrderShopUuid().toString());
  }
}
