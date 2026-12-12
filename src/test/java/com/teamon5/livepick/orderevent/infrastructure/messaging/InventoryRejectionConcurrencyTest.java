package com.teamon5.livepick.orderevent.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.order.application.service.OrderCancelServiceImpl;
import com.teamon5.livepick.order.application.service.OrderCommandService;
import com.teamon5.livepick.order.application.service.OrderCommandServiceImpl;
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
import com.teamon5.livepick.orderevent.infrastructure.repository.ProcessedEventRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

// 상품의 재고 확정 거절 이벤트가 동시에·중복으로 와도 주문 취소 요청은 한 번만 남는지 확인한다.
@Import({InventoryRejectionConsumer.class, ProcessedEventRepositoryImpl.class,
    OrderCancelServiceImpl.class, OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class InventoryRejectionConcurrencyTest extends MySqlIntegrationTest {

  private static final int EVENT_COUNT = 2;
  private static final int DELIVERY_COUNT = 3;

  @Autowired
  private InventoryRejectionConsumer consumer;

  @Autowired
  private OrderCommandService commandService;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @TestConfiguration
  static class JsonConfig {

    @Bean
    JsonMapper jsonMapper() {
      return JsonMapper.builder().build();
    }
  }

  // 같은 이벤트의 재전송과 다른 eventId의 거절이 겹친다.
  // 늦은 쪽이 낙관적 락으로 실패하면 Consumer가 다시 처리하는 것처럼 한 번 더 처리한다.
  @RepeatedTest(3)
  void 재고_확정_거절이_동시에_와도_취소_요청은_한_건만_남는다() throws Exception {
    Order order = savePaidOrder();
    List<String> messages = new ArrayList<>();
    for (int i = 0; i < EVENT_COUNT; i++) {
      String message = rejection(order);
      for (int j = 0; j < DELIVERY_COUNT; j++) {
        messages.add(message);
      }
    }
    List<Callable<Void>> deliveries = messages.stream()
        .<Callable<Void>>map(message -> () -> {
          consumer.consume(message);
          return null;
        })
        .toList();

    List<Throwable> results = ConcurrentRunner.run(deliveries);
    for (int i = 0; i < results.size(); i++) {
      if (results.get(i) != null) {
        consumer.consume(messages.get(i));
      }
    }

    assertThat(jdbcTemplate.queryForObject("SELECT status FROM orders WHERE order_uuid = ?",
        String.class, order.getOrderUuid().toString())).isEqualTo("CANCEL_REQUESTED");
    assertThat(jdbcTemplate.queryForObject("SELECT cancel_reason FROM orders WHERE order_uuid = ?",
        String.class, order.getOrderUuid().toString()))
        .isEqualTo("INVENTORY_RESERVATION_RELEASED");
    assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM order_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = 'OrderCancelRequested'", Long.class,
        order.getOrderUuid().toString())).isOne();
  }

  private Order savePaidOrder() {
    OrderItem item = OrderItem.create(UUID.randomUUID(), null, null, PurchaseSource.productPage(),
        new ProductSnapshot("머그", null, null, null), 10_000L, 10_000L, 1, 0L);
    OrderShop shop = OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, 3_000L, null, null,
        List.of(item));
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    Order order = Order.create(UUID.randomUUID(), "key-" + suffix, "ORD-" + suffix,
        OrderSource.DIRECT, null,
        new Receiver("홍길동", "010-1234-5678", "06236", "서울시", null, null, null),
        List.of(shop), LocalDateTime.now().withNano(0));
    TransactionTemplate transaction = new TransactionTemplate(transactionManager);
    Order created = transaction.execute(status -> commandService.create(order, Map.of()));
    return transaction.execute(status -> {
      Order found = orderRepository.findByOrderUuid(created.getOrderUuid()).orElseThrow();
      found.markPaid(LocalDateTime.now().withNano(0));
      return orderRepository.save(found);
    });
  }

  private static String rejection(Order order) {
    return """
        {"eventId":"%s","type":"InventoryConfirmationRejected","orderId":"%s"}
        """.formatted(UUID.randomUUID(), order.getOrderUuid());
  }
}
