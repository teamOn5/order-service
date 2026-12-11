package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.FINAL_AMOUNT;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.orderRow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.msa.common.event.EventJson;
import com.msa.common.event.order.OrderCancelRequestedEvent;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// 쿠폰 예약이 해제된 뒤 결제된 주문을 시스템 사유로 전액 취소 요청하는지 실제 MySQL로 확인한다.
@Import({OrderCancelServiceImpl.class, OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderCouponReleasedCancelServiceTest extends MySqlIntegrationTest {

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
  void 결제된_주문은_쿠폰_예약_해제_사유로_결제액_전부를_환불_요청한다() {
    Order order = savePaidOrder();

    cancelService.requestCouponReleasedCancel(order.getOrderUuid());

    assertThat(orderRow(jdbcTemplate, order))
        .containsEntry("status", "CANCEL_REQUESTED")
        .containsEntry("status_before_cancel", "PAID");
    OrderCancelRequestedEvent event = cancelRequested(order);
    assertThat(event.cancelType()).isEqualTo("FULL");
    assertThat(event.orderItemUuids()).containsExactly(
        order.getShops().get(0).getItems().get(0).getOrderItemUuid().toString());
    assertThat(event.refundAmount()).isEqualTo(FINAL_AMOUNT);
    assertThat(event.requestedBy()).isEqualTo("SYSTEM");
    assertThat(event.reason()).isEqualTo("COUPON_RESERVATION_RELEASED");
    assertThat(event.reasonDetail()).isNull();
  }

  @Test
  void 이미_취소_요청_중인_주문은_새로_요청하지_않는다() {
    Order order = savePaidOrder();
    cancelService.requestCouponReleasedCancel(order.getOrderUuid());
    String cancelRequestUuid = (String) orderRow(jdbcTemplate, order).get("cancel_request_uuid");

    cancelService.requestCouponReleasedCancel(order.getOrderUuid());

    assertThat(orderRow(jdbcTemplate, order))
        .containsEntry("cancel_request_uuid", cancelRequestUuid);
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isOne();
  }

  @Test
  void 배송이_시작된_주문은_취소하지_않고_건너뛴다() {
    Order order = savePaidOrder();
    startDelivery(order);

    cancelService.requestCouponReleasedCancel(order.getOrderUuid());

    assertThat(orderRow(jdbcTemplate, order)).containsEntry("status", "PAID");
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isZero();
  }

  @Test
  void 없는_주문은_건너뛴다() {
    assertThatCode(() -> cancelService.requestCouponReleasedCancel(UUID.randomUUID()))
        .doesNotThrowAnyException();
  }

  private Order savePaidOrder() {
    Order order = OrderCancelFixture.saveOrder(commandService, transactionManager);
    return OrderCancelFixture.markPaid(orderRepository, transactionManager, order);
  }

  private void startDelivery(Order order) {
    new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
      Order found = orderRepository.findByOrderUuid(order.getOrderUuid()).orElseThrow();
      OrderShop shop = found.getShops().get(0);
      found.updateDelivery(shop.getOrderShopUuid(), DeliveryStatus.IN_DELIVERY, "CJ", "1234",
          LocalDateTime.now().withNano(0));
      orderRepository.save(found);
    });
  }

  private OrderCancelRequestedEvent cancelRequested(Order order) {
    String payload = jdbcTemplate.queryForObject("SELECT payload FROM order_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = 'OrderCancelRequested'", String.class,
        order.getOrderUuid().toString());
    return EventJson.fromJson(payload, OrderCancelRequestedEvent.class).payload();
  }
}
