package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.orderRow;
import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.dto.OrderCompletedEvent;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

@Import({OrderCompleteServiceImpl.class, OrderDeliveryServiceImpl.class,
    OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderCompleteConcurrencyTest extends MySqlIntegrationTest {

  private static final int REQUEST_COUNT = 10;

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

  // 진 쪽은 낙관적 락 충돌 뒤 재시도에서 이미 확정된 주문을 보고 그대로 돌려준다.
  @Test
  void 구매_확정을_연타해도_모두_성공하고_이벤트는_한_건이다() throws Exception {
    Order order = deliveredOrder();
    List<Callable<Object>> requests = new ArrayList<>();
    for (int i = 0; i < REQUEST_COUNT; i++) {
      requests.add(() -> completeService.confirm(order.getAccountUuid(), order.getOrderUuid()));
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).containsOnlyNulls();
    assertThat(orderRow(jdbcTemplate, order)).containsEntry("status", "COMPLETED");
    assertThat(countEvents(jdbcTemplate, order, OrderCompletedEvent.EVENT_TYPE)).isOne();
  }

  // 구매자 확정과 자동 확정이 겹쳐도 주문은 한 번만 확정되고 이벤트도 한 건이다.
  @RepeatedTest(5)
  void 구매자_확정과_자동_확정이_동시에_와도_한_번만_확정된다() throws Exception {
    Order order = deliveredOrder();
    LocalDateTime deliveredBefore = LocalDateTime.now().plusMinutes(1);
    List<Callable<Object>> requests = List.of(
        () -> completeService.confirm(order.getAccountUuid(), order.getOrderUuid()),
        () -> completeService.autoComplete(deliveredBefore, 100));

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).containsOnlyNulls();
    assertThat(orderRow(jdbcTemplate, order)).containsEntry("status", "COMPLETED");
    assertThat(countEvents(jdbcTemplate, order, OrderCompletedEvent.EVENT_TYPE)).isOne();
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
}
