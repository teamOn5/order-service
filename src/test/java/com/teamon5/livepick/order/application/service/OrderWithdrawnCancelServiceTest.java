package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.orderRow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.msa.common.event.EventJson;
import com.msa.common.event.order.OrderCancelRequestedEvent;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// 탈퇴 회원의 결제 전 주문만 시스템 사유로 취소 요청하는지 실제 MySQL로 확인한다.
@Import({OrderCancelServiceImpl.class, OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderWithdrawnCancelServiceTest extends MySqlIntegrationTest {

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
  void 탈퇴_회원의_결제_전_주문을_모두_탈퇴_사유로_취소_요청한다() {
    UUID accountUuid = UUID.randomUUID();
    Order first = saveOrder(accountUuid);
    Order second = saveOrder(accountUuid);

    cancelService.requestWithdrawnCancel(accountUuid);

    for (Order order : new Order[] {first, second}) {
      assertThat(orderRow(jdbcTemplate, order))
          .containsEntry("status", "CANCEL_REQUESTED")
          .containsEntry("status_before_cancel", "CREATED");
      assertThat(jdbcTemplate.queryForObject("SELECT cancel_reason FROM orders"
          + " WHERE order_uuid = ?", String.class, order.getOrderUuid().toString()))
          .isEqualTo("USER_WITHDRAWN");
      OrderCancelRequestedEvent event = cancelRequested(order);
      assertThat(event.cancelType()).isEqualTo("FULL");
      assertThat(event.refundAmount()).isZero();
      assertThat(event.requestedBy()).isEqualTo("SYSTEM");
      assertThat(event.reason()).isEqualTo("USER_WITHDRAWN");
      assertThat(event.reasonDetail()).isNull();
    }
  }

  @Test
  void 결제된_주문은_그대로_둔다() {
    UUID accountUuid = UUID.randomUUID();
    Order paid = OrderCancelFixture.markPaid(orderRepository, transactionManager,
        saveOrder(accountUuid));

    cancelService.requestWithdrawnCancel(accountUuid);

    assertThat(orderRow(jdbcTemplate, paid)).containsEntry("status", "PAID");
    assertThat(countEvents(jdbcTemplate, paid, "OrderCancelRequested")).isZero();
  }

  @Test
  void 다른_회원의_주문은_건드리지_않는다() {
    Order other = saveOrder(UUID.randomUUID());

    cancelService.requestWithdrawnCancel(UUID.randomUUID());

    assertThat(orderRow(jdbcTemplate, other)).containsEntry("status", "CREATED");
    assertThat(countEvents(jdbcTemplate, other, "OrderCancelRequested")).isZero();
  }

  @Test
  void 주문이_없는_회원은_아무것도_하지_않는다() {
    assertThatCode(() -> cancelService.requestWithdrawnCancel(UUID.randomUUID()))
        .doesNotThrowAnyException();
  }

  // 상품 10,000원 + 배송비 3,000원 결제 전 주문을 회원을 지정해 저장한다.
  private Order saveOrder(UUID accountUuid) {
    OrderItem item = OrderItem.create(UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("머그", null, null, null), 10_000L,
        10_000L, 1, 0L);
    OrderShop shop = OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, 3_000L, null, null,
        List.of(item));
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    Order order = Order.create(accountUuid, "key-" + suffix, "ORD-" + suffix,
        OrderSource.DIRECT, null, new Receiver("홍길동", "010-1234-5678", "06236", "서울시",
            null, null, null), List.of(shop), LocalDateTime.now().withNano(0));
    return new TransactionTemplate(transactionManager)
        .execute(status -> commandService.create(order, Map.of()));
  }

  private OrderCancelRequestedEvent cancelRequested(Order order) {
    String payload = jdbcTemplate.queryForObject("SELECT payload FROM order_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = 'OrderCancelRequested'", String.class,
        order.getOrderUuid().toString());
    return EventJson.fromJson(payload, OrderCancelRequestedEvent.class).payload();
  }
}
