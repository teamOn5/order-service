package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.orderRow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.ErrorCode;
import com.msa.common.event.EventJson;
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

// 배송 변경이 order_shops와 OrderDeliveryUpdated를 한 트랜잭션에 남기고 주문 version을 올리는지 확인한다.
@Import({OrderDeliveryServiceImpl.class, OrderCancelServiceImpl.class,
    OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderDeliveryServiceImplTest extends MySqlIntegrationTest {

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
  void 발송하면_송장을_저장하고_주문_version을_올리고_알림_이벤트를_남긴다() {
    Order order = paidOrder(2);
    OrderShop shop = order.getShops().get(1);
    long versionBefore = version(order);

    OrderShop shipped = deliveryService.updateDelivery(shop.getShopUuid(),
        shop.getOrderShopUuid(), DeliveryStatus.IN_DELIVERY, " CJ ", " 1234 ");

    assertThat(shipped.getDeliveryStatus()).isEqualTo(DeliveryStatus.IN_DELIVERY);
    assertThat(shopRow(shop))
        .containsEntry("delivery_status", "IN_DELIVERY")
        .containsEntry("courier_company", "CJ")
        .containsEntry("tracking_number", "1234")
        .containsEntry("delivered_at", null);
    assertThat(shopRow(shop).get("shipped_at")).isNotNull();
    assertThat(shopRow(order.getShops().get(0)))
        .containsEntry("delivery_status", "READY_FOR_SHIPPING");
    assertThat(version(order)).isEqualTo(versionBefore + 1);
    assertThat(orderRow(jdbcTemplate, order)).containsEntry("status", "PAID");
    List<OrderDeliveryUpdatedEvent> events = deliveryEvents(order);
    assertThat(events).singleElement().satisfies(event -> {
      assertThat(event.orderUuid()).isEqualTo(order.getOrderUuid().toString());
      assertThat(event.orderShopUuid()).isEqualTo(shop.getOrderShopUuid().toString());
      assertThat(event.shopUuid()).isEqualTo(shop.getShopUuid().toString());
      assertThat(event.accountUuid()).isEqualTo(order.getAccountUuid().toString());
      assertThat(event.deliveryStatus()).isEqualTo("IN_DELIVERY");
      assertThat(event.courierCompany()).isEqualTo("CJ");
      assertThat(event.trackingNumber()).isEqualTo("1234");
      assertThat(event.orderItemUuids()).containsExactly(
          shop.getItems().get(0).getOrderItemUuid().toString());
    });
  }

  @Test
  void 송장_수정과_배송_완료도_저장하고_바뀔_때마다_이벤트를_남긴다() {
    Order order = paidOrder(1);
    OrderShop shop = order.getShops().get(0);
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.IN_DELIVERY, "CJ", "1234");
    Object shippedAt = shopRow(shop).get("shipped_at");

    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.IN_DELIVERY, "HANJIN", "5678");
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.DELIVERED, null, null);

    Map<String, Object> row = shopRow(shop);
    assertThat(row)
        .containsEntry("delivery_status", "DELIVERED")
        .containsEntry("courier_company", "HANJIN")
        .containsEntry("tracking_number", "5678")
        .containsEntry("shipped_at", shippedAt);
    assertThat(row.get("delivered_at")).isNotNull();
    assertThat(deliveryEvents(order)).extracting(OrderDeliveryUpdatedEvent::deliveryStatus)
        .containsExactlyInAnyOrder("IN_DELIVERY", "IN_DELIVERY", "DELIVERED");
    assertThat(orderRepository.findByOrderUuid(order.getOrderUuid()).orElseThrow()
        .getShops().get(0).getShipment().trackingNumber()).isEqualTo("5678");
  }

  @Test
  void 다른_쇼핑몰이나_결제_전_주문이면_404() {
    Order paid = paidOrder(1);
    Order unpaid = OrderCancelFixture.saveOrder(commandService, transactionManager);
    OrderShop unpaidShop = unpaid.getShops().get(0);

    assertErrorCode(() -> deliveryService.updateDelivery(UUID.randomUUID(),
            paid.getShops().get(0).getOrderShopUuid(), DeliveryStatus.IN_DELIVERY, "CJ", "1"),
        OrderErrorCode.ORDER_NOT_FOUND);
    assertErrorCode(() -> deliveryService.updateDelivery(unpaidShop.getShopUuid(),
            unpaidShop.getOrderShopUuid(), DeliveryStatus.IN_DELIVERY, "CJ", "1"),
        OrderErrorCode.ORDER_NOT_FOUND);
  }

  @Test
  void 취소_요청_중인_주문은_발송할_수_없고_아무것도_남기지_않는다() {
    Order order = paidOrder(1);
    OrderShop shop = order.getShops().get(0);
    cancelService.requestCancel(order.getAccountUuid(), order.getOrderUuid(), null);

    assertErrorCode(() -> deliveryService.updateDelivery(shop.getShopUuid(),
            shop.getOrderShopUuid(), DeliveryStatus.IN_DELIVERY, "CJ", "1234"),
        OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);

    assertThat(shopRow(shop)).containsEntry("delivery_status", "READY_FOR_SHIPPING")
        .containsEntry("tracking_number", null);
    assertThat(countEvents(jdbcTemplate, order, OrderEventType.DELIVERY_UPDATED)).isZero();
  }

  private Order paidOrder(int shopCount) {
    return OrderCancelFixture.markPaid(orderRepository, transactionManager,
        OrderCancelFixture.saveOrder(commandService, transactionManager, shopCount));
  }

  private long version(Order order) {
    return jdbcTemplate.queryForObject("SELECT version FROM orders WHERE order_uuid = ?",
        Long.class, order.getOrderUuid().toString());
  }

  private Map<String, Object> shopRow(OrderShop shop) {
    return jdbcTemplate.queryForMap("SELECT delivery_status, courier_company, tracking_number,"
            + " shipped_at, delivered_at FROM order_shops WHERE order_shop_uuid = ?",
        shop.getOrderShopUuid().toString());
  }

  private List<OrderDeliveryUpdatedEvent> deliveryEvents(Order order) {
    return jdbcTemplate.queryForList("SELECT payload FROM order_outbox WHERE aggregate_uuid = ?"
                + " AND event_type = ?", String.class, order.getOrderUuid().toString(),
            OrderEventType.DELIVERY_UPDATED).stream()
        .map(payload -> EventJson.fromJson(payload, OrderDeliveryUpdatedEvent.class).payload())
        .toList();
  }

  private static void assertErrorCode(ThrowingCallable callable, ErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
