package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.orderRow;
import static org.assertj.core.api.Assertions.assertThat;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.order.OrderDeliveryUpdatedEvent;
import com.msa.common.event.order.OrderEventType;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

@Import({OrderDeliveryServiceImpl.class, OrderCancelServiceImpl.class,
    OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderDeliveryConcurrencyTest extends MySqlIntegrationTest {

  private static final int REQUEST_COUNT = 10;

  @Autowired
  private OrderDeliveryService deliveryService;

  @Autowired
  private OrderCancelService cancelService;

  @Autowired
  private OrderCommandService commandService;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 발송을_연타해도_한_번만_반영되고_이벤트도_한_건이다() throws Exception {
    Order order = paidOrder(1);
    OrderShop shop = order.getShops().get(0);
    List<Callable<Object>> requests = new ArrayList<>();
    for (int i = 0; i < REQUEST_COUNT; i++) {
      requests.add(() -> deliveryService.updateDelivery(shop.getShopUuid(),
          shop.getOrderShopUuid(), DeliveryStatus.IN_DELIVERY, "CJ", "1234"));
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).filteredOn(result -> result == null).hasSize(1);
    assertThat(results).filteredOn(result -> result != null)
        .hasSize(REQUEST_COUNT - 1)
        .allSatisfy(result -> assertThat(result).isInstanceOf(BusinessException.class)
            .extracting("errorCode").isEqualTo(OrderErrorCode.DELIVERY_ALREADY_UPDATED));
    assertThat(countEvents(jdbcTemplate, order, OrderEventType.DELIVERY_UPDATED)).isOne();
  }

  // 둘 다 성공하면 취소 요청 중인데 배송 중인 주문이 생긴다. 어느 쪽이 이기든 한쪽만 반영돼야 한다.
  @RepeatedTest(10)
  void 발송과_취소_요청이_동시에_와도_한쪽만_반영된다() throws Exception {
    Order order = paidOrder(1);
    OrderShop shop = order.getShops().get(0);
    List<Callable<Object>> requests = List.of(
        () -> deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
            DeliveryStatus.IN_DELIVERY, "CJ", "1234"),
        () -> cancelService.requestCancel(order.getAccountUuid(), order.getOrderUuid(), null));

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).filteredOn(result -> result == null).hasSize(1);
    long deliveryEvents = countEvents(jdbcTemplate, order, OrderEventType.DELIVERY_UPDATED);
    long cancelEvents = countEvents(jdbcTemplate, order, "OrderCancelRequested");
    String deliveryStatus = jdbcTemplate.queryForObject("SELECT delivery_status FROM order_shops"
        + " WHERE order_shop_uuid = ?", String.class, shop.getOrderShopUuid().toString());
    Map<String, Object> orderRow = orderRow(jdbcTemplate, order);
    if (results.get(0) == null) {
      assertThat(results.get(1)).isInstanceOf(BusinessException.class)
          .extracting("errorCode").isEqualTo(OrderErrorCode.DELIVERY_ALREADY_STARTED);
      assertThat(orderRow).containsEntry("status", "PAID");
      assertThat(deliveryStatus).isEqualTo("IN_DELIVERY");
      assertThat(deliveryEvents).isOne();
      assertThat(cancelEvents).isZero();
    } else {
      assertThat(results.get(0)).isInstanceOf(BusinessException.class)
          .extracting("errorCode").isEqualTo(OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
      assertThat(orderRow).containsEntry("status", "CANCEL_REQUESTED");
      assertThat(deliveryStatus).isEqualTo("READY_FOR_SHIPPING");
      assertThat(deliveryEvents).isZero();
      assertThat(cancelEvents).isOne();
    }
  }

  private Order paidOrder(int shopCount) {
    return OrderCancelFixture.markPaid(orderRepository, transactionManager,
        OrderCancelFixture.saveOrder(commandService, transactionManager, shopCount));
  }
}
