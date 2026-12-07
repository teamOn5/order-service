package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// 취소 요청 통합 테스트가 함께 쓰는 주문 저장과 조회 도우미다.
final class OrderCancelFixture {

  static final long FINAL_AMOUNT = 13_000L;

  private OrderCancelFixture() {
  }

  // 상품 10,000원 + 배송비 3,000원 결제 전 주문을 저장한다.
  static Order saveOrder(OrderCommandService commandService,
      PlatformTransactionManager transactionManager) {
    return saveOrder(commandService, transactionManager, 1);
  }

  // 쇼핑몰마다 상품 10,000원 + 배송비 3,000원이다.
  static Order saveOrder(OrderCommandService commandService,
      PlatformTransactionManager transactionManager, int shopCount) {
    List<OrderShop> shops = IntStream.range(0, shopCount).mapToObj(i -> shop()).toList();
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    Order order = Order.create(UUID.randomUUID(), "key-" + suffix, "ORD-" + suffix,
        OrderSource.DIRECT, null, new Receiver("홍길동", "010-1234-5678", "06236", "서울시",
            null, null, null), shops, LocalDateTime.now().withNano(0));
    return new TransactionTemplate(transactionManager)
        .execute(status -> commandService.create(order, Map.of()));
  }

  private static OrderShop shop() {
    OrderItem item = OrderItem.create(UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("머그", null, null, null), 10_000L,
        10_000L, 1, 0L);
    return OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, 3_000L, null, null,
        List.of(item));
  }

  static Order markPaid(OrderRepository repository, PlatformTransactionManager transactionManager,
      Order order) {
    return new TransactionTemplate(transactionManager).execute(status -> {
      Order found = repository.findByOrderUuid(order.getOrderUuid()).orElseThrow();
      found.markPaid(LocalDateTime.now().withNano(0));
      return repository.save(found);
    });
  }

  static Map<String, Object> orderRow(JdbcTemplate jdbcTemplate, Order order) {
    return jdbcTemplate.queryForMap("SELECT status, status_before_cancel, cancel_request_uuid,"
        + " paid_at FROM orders WHERE order_uuid = ?", order.getOrderUuid().toString());
  }

  static long countEvents(JdbcTemplate jdbcTemplate, Order order, String eventType) {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM order_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = ?", Long.class,
        order.getOrderUuid().toString(), eventType);
  }
}
