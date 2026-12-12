package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.FINAL_AMOUNT;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.orderRow;
import static org.assertj.core.api.Assertions.assertThat;

import com.msa.common.event.order.OrderEventType;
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
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponQueryServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

// 반품 승인 뒤 payment 환불 결과가 주문·묶음·상품·반품 상태에 함께 반영되는지 확인한다.
@Import({OrderReturnServiceImpl.class, OrderReturnRepositoryImpl.class,
    OrderPaymentServiceImpl.class, OrderDeliveryServiceImpl.class,
    OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponQueryServiceImpl.class,
    OrderCouponRepositoryImpl.class, OrderEventPublishServiceImpl.class,
    OutboxEventRepositoryImpl.class})
class OrderReturnRefundTest extends MySqlIntegrationTest {

  private static final LocalDateTime CANCELED_AT = LocalDateTime.of(2026, 12, 12, 15, 0);

  @Autowired
  private OrderReturnService returnService;

  @Autowired
  private OrderPaymentService paymentService;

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
  void 환불이_끝나면_주문은_취소되고_묶음은_반품_완료_상품은_환불_반품은_완료된다() {
    Order order = approvedOrder();

    paymentService.confirmCancel(order.getOrderUuid(), cancelRequestUuid(order), FINAL_AMOUNT,
        CANCELED_AT);

    assertThat(orderRow(jdbcTemplate, order).get("status")).isEqualTo("CANCELED");
    assertThat(shopDeliveryStatus(order)).isEqualTo("RETURNED");
    assertThat(itemStatuses(order)).containsOnly("REFUNDED");
    Map<String, Object> returnRow = returnRow(order);
    assertThat(returnRow.get("status")).isEqualTo("COMPLETED");
    assertThat(returnRow.get("completed_at")).isNotNull();
    assertThat(countEvents(jdbcTemplate, order, OrderEventType.CANCELED)).isOne();
  }

  @Test
  void 환불이_실패하면_반품_신청으로_돌아가_다시_승인할_수_있다() {
    Order order = approvedOrder();

    paymentService.revertCancel(order.getOrderUuid(), cancelRequestUuid(order));

    assertThat(orderRow(jdbcTemplate, order).get("status")).isEqualTo("PAID");
    assertThat(orderRow(jdbcTemplate, order).get("cancel_request_uuid")).isNull();
    assertThat(shopDeliveryStatus(order)).isEqualTo("RETURN_REQUESTED");
    assertThat(itemStatuses(order)).containsOnly("RETURN_REQUESTED");
    Map<String, Object> returnRow = returnRow(order);
    assertThat(returnRow.get("status")).isEqualTo("REQUESTED");
    assertThat(returnRow.get("decided_at")).isNull();

    OrderShop shop = order.getShops().get(0);
    returnService.approveReturn(shop.getShopUuid(), shop.getOrderShopUuid());
    assertThat(orderRow(jdbcTemplate, order).get("status")).isEqualTo("CANCEL_REQUESTED");
    assertThat(countEvents(jdbcTemplate, order, OrderEventType.CANCEL_REQUESTED)).isEqualTo(2);
  }

  @Test
  void 환불_완료를_여러_번_받아도_반품은_한_번만_완료된다() throws Exception {
    Order order = approvedOrder();
    UUID cancelRequestUuid = cancelRequestUuid(order);
    List<Callable<Object>> requests = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      requests.add(() -> {
        paymentService.confirmCancel(order.getOrderUuid(), cancelRequestUuid, FINAL_AMOUNT,
            CANCELED_AT);
        return null;
      });
    }

    ConcurrentRunner.run(requests);

    assertThat(orderRow(jdbcTemplate, order).get("status")).isEqualTo("CANCELED");
    assertThat(returnRow(order).get("status")).isEqualTo("COMPLETED");
    assertThat(countEvents(jdbcTemplate, order, OrderEventType.CANCELED)).isOne();
  }

  private Order approvedOrder() {
    Order order = OrderCancelFixture.markPaid(orderRepository, transactionManager,
        OrderCancelFixture.saveOrder(commandService, transactionManager, 1));
    OrderShop shop = order.getShops().get(0);
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.IN_DELIVERY, "CJ", "1234");
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.DELIVERED, null, null);
    returnService.requestReturn(order.getAccountUuid(), order.getOrderUuid(),
        new OrderReturnCommand(shop.getOrderShopUuid(), ReturnReason.DEFECT_SELLER, null,
            PickupMethod.COURIER_PICKUP, null));
    returnService.approveReturn(shop.getShopUuid(), shop.getOrderShopUuid());
    return order;
  }

  private UUID cancelRequestUuid(Order order) {
    return UUID.fromString((String) orderRow(jdbcTemplate, order).get("cancel_request_uuid"));
  }

  private Map<String, Object> returnRow(Order order) {
    return jdbcTemplate.queryForMap("SELECT status, decided_at, completed_at FROM order_returns"
        + " WHERE order_uuid = ?", order.getOrderUuid().toString());
  }

  private String shopDeliveryStatus(Order order) {
    return jdbcTemplate.queryForObject("SELECT delivery_status FROM order_shops"
            + " WHERE order_shop_uuid = ?", String.class,
        order.getShops().get(0).getOrderShopUuid().toString());
  }

  private List<String> itemStatuses(Order order) {
    return jdbcTemplate.queryForList("SELECT i.status FROM order_items i"
        + " JOIN order_shops s ON i.order_shop_id = s.id WHERE s.order_shop_uuid = ?",
        String.class, order.getShops().get(0).getOrderShopUuid().toString());
  }
}
