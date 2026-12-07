package com.teamon5.livepick.order.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishService;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// 주문 저장과 OrderCreated Outbox 저장이 한 트랜잭션으로 묶이는지 실제 MySQL로 확인한다.
@Import({OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderCreateOutboxTest extends MySqlIntegrationTest {

  @Autowired
  private OrderCommandService orderCommandService;

  @MockitoSpyBean
  private OrderEventPublishService orderEventPublishService;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 주문을_저장하면_같은_주문의_OrderCreated가_한_건_남는다() {
    Order order = newOrder();

    orderCommandService.create(order, Map.of());

    assertThat(countOrders(order)).isOne();
    assertThat(countEvents(order)).isOne();
  }

  @Test
  void 주문_저장_트랜잭션이_롤백되면_이벤트도_남지_않는다() {
    Order order = newOrder();

    new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
      orderCommandService.create(order, Map.of());
      status.setRollbackOnly();
    });

    assertThat(countOrders(order)).isZero();
    assertThat(countEvents(order)).isZero();
  }

  @Test
  void 이벤트_저장에_실패하면_주문도_저장되지_않는다() {
    Order order = newOrder();
    // 트랜잭션 프록시를 거치지 않도록 스파이 본체에 스텁한다.
    OrderEventPublishService spy = AopTestUtils.getUltimateTargetObject(orderEventPublishService);
    doThrow(new IllegalStateException("outbox 저장 실패")).when(spy).publish(any());

    assertThatThrownBy(() -> orderCommandService.create(order, Map.of()))
        .isInstanceOf(IllegalStateException.class);

    assertThat(countOrders(order)).isZero();
  }

  private long countOrders(Order order) {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM orders WHERE order_uuid = ?",
        Long.class, order.getOrderUuid().toString());
  }

  private long countEvents(Order order) {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM order_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = 'OrderCreated'", Long.class,
        order.getOrderUuid().toString());
  }

  private static Order newOrder() {
    OrderItem item = OrderItem.create(UUID.randomUUID(), null, null, PurchaseSource.productPage(),
        new ProductSnapshot("머그", null, null, null), 12_000L, 10_000L, 1, 0L);
    OrderShop shop = OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, 3_000L, null, null,
        List.of(item));
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    return Order.create(UUID.randomUUID(), "key-" + suffix, "ORD-" + suffix,
        OrderSource.DIRECT, null, new Receiver("홍길동", "010-1234-5678", "06236", "서울시",
            null, null, null), List.of(shop), LocalDateTime.now().withNano(0));
  }
}
