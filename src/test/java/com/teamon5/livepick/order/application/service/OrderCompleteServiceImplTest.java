package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.core.error.ErrorCode;
import com.msa.common.event.EventJson;
import com.msa.common.event.order.OrderCompletedEvent;
import com.msa.common.event.order.OrderEventType;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

// 구매 확정이 orders.completed_at과 OrderCompleted를 한 트랜잭션에 남기는지 확인한다.
@Import({OrderCompleteServiceImpl.class, OrderDeliveryServiceImpl.class,
    OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderCompleteServiceImplTest extends MySqlIntegrationTest {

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
  void 배송이_모두_끝난_주문을_확정하면_완료_시각과_구매_확정_이벤트를_남긴다() {
    Order order = deliveredOrder(2);

    Order completed = completeService.confirm(order.getAccountUuid(), order.getOrderUuid());

    assertThat(completed.getStatus()).isEqualTo(OrderStatus.COMPLETED);
    Map<String, Object> row = orderRow(order);
    assertThat(row).containsEntry("status", "COMPLETED");
    assertThat(row.get("completed_at")).isNotNull();
    assertThat(orderRepository.findByOrderUuid(order.getOrderUuid()).orElseThrow()
        .getCompletedAt()).isEqualTo(completed.getCompletedAt());
    assertThat(completedEvents(order)).singleElement().satisfies(event -> {
      assertThat(event.orderUuid()).isEqualTo(order.getOrderUuid().toString());
      assertThat(event.orderNumber()).isEqualTo(order.getOrderNumber());
      assertThat(event.accountUuid()).isEqualTo(order.getAccountUuid().toString());
      assertThat(event.completedBy()).isEqualTo("BUYER");
      assertThat(event.items()).hasSize(2);
      assertThat(event.completedAt()).isNotNull();
    });
  }

  @Test
  void 이미_확정한_주문은_같은_결과를_돌려주고_이벤트를_다시_남기지_않는다() {
    Order order = deliveredOrder(1);
    Order first = completeService.confirm(order.getAccountUuid(), order.getOrderUuid());

    Order second = completeService.confirm(order.getAccountUuid(), order.getOrderUuid());

    assertThat(second.getStatus()).isEqualTo(OrderStatus.COMPLETED);
    assertThat(second.getCompletedAt()).isEqualTo(first.getCompletedAt());
    assertThat(countEvents(jdbcTemplate, order, OrderEventType.COMPLETED)).isOne();
  }

  @Test
  void 배송이_끝나지_않은_쇼핑몰이_있으면_409이고_아무것도_남기지_않는다() {
    Order order = paidOrder(2);
    deliver(order.getShops().get(0));

    assertErrorCode(() -> completeService.confirm(order.getAccountUuid(), order.getOrderUuid()),
        OrderErrorCode.DELIVERY_NOT_COMPLETED);

    assertThat(orderRow(order)).containsEntry("status", "PAID")
        .containsEntry("completed_at", null);
    assertThat(countEvents(jdbcTemplate, order, OrderEventType.COMPLETED)).isZero();
  }

  @Test
  void 계정이_없으면_401_남의_주문이나_없는_주문이면_404() {
    Order order = deliveredOrder(1);

    assertErrorCode(() -> completeService.confirm(null, order.getOrderUuid()),
        CommonErrorCode.UNAUTHORIZED);
    assertErrorCode(() -> completeService.confirm(UUID.randomUUID(), order.getOrderUuid()),
        OrderErrorCode.ORDER_NOT_FOUND);
    assertErrorCode(() -> completeService.confirm(order.getAccountUuid(), UUID.randomUUID()),
        OrderErrorCode.ORDER_NOT_FOUND);
  }

  private Order deliveredOrder(int shopCount) {
    Order order = paidOrder(shopCount);
    order.getShops().forEach(this::deliver);
    return order;
  }

  private Order paidOrder(int shopCount) {
    return OrderCancelFixture.markPaid(orderRepository, transactionManager,
        OrderCancelFixture.saveOrder(commandService, transactionManager, shopCount));
  }

  private void deliver(OrderShop shop) {
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.IN_DELIVERY, "CJ", "1234");
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.DELIVERED, null, null);
  }

  private Map<String, Object> orderRow(Order order) {
    return jdbcTemplate.queryForMap("SELECT status, completed_at FROM orders"
        + " WHERE order_uuid = ?", order.getOrderUuid().toString());
  }

  private List<OrderCompletedEvent> completedEvents(Order order) {
    return jdbcTemplate.queryForList("SELECT payload FROM order_outbox WHERE aggregate_uuid = ?"
                + " AND event_type = ?", String.class, order.getOrderUuid().toString(),
            OrderEventType.COMPLETED).stream()
        .map(payload -> EventJson.fromJson(payload, OrderCompletedEvent.class).payload())
        .toList();
  }

  private static void assertErrorCode(ThrowingCallable callable, ErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
