package com.teamon5.livepick.orderevent.application.service;

import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventJson;
import com.teamon5.livepick.order.application.service.OrderCommandService;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.orderevent.application.dto.PaymentApprovedEvent;
import com.teamon5.livepick.orderevent.application.dto.PaymentFailedEvent;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// 결제 이벤트 통합 테스트가 함께 쓰는 주문 저장과 메시지 생성 도우미다.
final class PaymentEventFixture {

  static final long PRODUCT_AMOUNT = 10_000L;
  static final long DISCOUNT = 1_000L;
  static final long DELIVERY_FEE = 3_000L;
  static final long FINAL_AMOUNT = PRODUCT_AMOUNT - DISCOUNT + DELIVERY_FEE;

  private PaymentEventFixture() {
  }

  // 쇼핑몰 쿠폰 1장을 적용한 주문을 저장한다. 생성 트랜잭션은 MANDATORY 이벤트 저장을 위해 직접 연다.
  static Order saveOrder(OrderCommandService commandService,
      PlatformTransactionManager transactionManager) {
    OrderItem item = OrderItem.create(UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("머그", null, null, null),
        PRODUCT_AMOUNT, PRODUCT_AMOUNT, 1, DISCOUNT);
    OrderShop shop = OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, DELIVERY_FEE, null,
        null, List.of(item));
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    Order order = Order.create(UUID.randomUUID(), "key-" + suffix, "ORD-" + suffix,
        OrderSource.DIRECT, null, new Receiver("홍길동", "010-1234-5678", "06236", "서울시",
            null, null, null), List.of(shop), LocalDateTime.now().withNano(0));
    CouponDiscount coupon = new CouponDiscount(UUID.randomUUID(), UUID.randomUUID(),
        "1천원 할인", null, "FIXED", DISCOUNT, null, null, 0L, DISCOUNT);
    return new TransactionTemplate(transactionManager).execute(status ->
        commandService.create(order, Map.of(shop.getOrderShopUuid(), coupon)));
  }

  static String approved(Order order, long amount) {
    return EventJson.toJson(EventEnvelope.of(new PaymentApprovedEvent(
        UUID.randomUUID().toString(), order.getOrderUuid().toString(), amount, "CARD",
        Instant.now())));
  }

  static String failed(Order order) {
    return EventJson.toJson(EventEnvelope.of(new PaymentFailedEvent(
        UUID.randomUUID().toString(), order.getOrderUuid().toString(), "REJECT_CARD", "한도 초과",
        Instant.now())));
  }

  static String status(JdbcTemplate jdbcTemplate, Order order) {
    return jdbcTemplate.queryForObject("SELECT status FROM orders WHERE order_uuid = ?",
        String.class, order.getOrderUuid().toString());
  }

  static long countEvents(JdbcTemplate jdbcTemplate, Order order, String eventType) {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM order_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = ?", Long.class,
        order.getOrderUuid().toString(), eventType);
  }
}
