package com.teamon5.livepick.order.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.PurchaseChannel;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.orderevent.application.dto.AppliedCoupon;
import com.teamon5.livepick.orderevent.application.dto.OrderCreatedEvent;
import com.teamon5.livepick.orderevent.application.dto.OrderItemLine;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderCreatedEventsTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 10, 0);
  private static final Receiver RECEIVER = new Receiver("홍길동", "010-1234-5678", "06236",
      "서울시 강남구 테헤란로 1", null, null, null);

  @Test
  void 주문_금액과_상품_줄을_계약서_필드로_옮긴다() {
    UUID option = UUID.randomUUID();
    UUID cartItem = UUID.randomUUID();
    UUID live = UUID.randomUUID();
    OrderItem knit = OrderItem.create(UUID.randomUUID(), option, cartItem,
        new PurchaseSource(PurchaseChannel.LIVE, live, "라이브"),
        new ProductSnapshot("울 니트", "M", null, null), 25_000L, 20_000L, 2, 5_000L);
    OrderShop shop = OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, 3_000L, null, null,
        List.of(knit));
    Order order = order(OrderSource.CART, shop);

    OrderCreatedEvent event = OrderCreatedEvents.from(order, Map.of());

    assertThat(event.orderUuid()).isEqualTo(order.getOrderUuid().toString());
    assertThat(event.orderNumber()).isEqualTo(order.getOrderNumber());
    assertThat(event.accountUuid()).isEqualTo(order.getAccountUuid().toString());
    assertThat(event.orderSource()).isEqualTo("CART");
    assertThat(event.orderName()).isEqualTo("울 니트");
    assertThat(event.totalProductAmount()).isEqualTo(40_000L);
    assertThat(event.totalDiscountAmount()).isEqualTo(5_000L);
    assertThat(event.totalDeliveryFee()).isEqualTo(3_000L);
    assertThat(event.finalPaymentAmount()).isEqualTo(38_000L);
    assertThat(event.orderedAt()).isEqualTo(NOW.atZone(ZoneId.systemDefault()).toInstant());
    assertThat(event.coupons()).isEmpty();
    assertThat(event.items()).containsExactly(new OrderItemLine(
        knit.getOrderItemUuid().toString(), shop.getShopUuid().toString(),
        knit.getProductUuid().toString(), option.toString(), 2, 20_000L, 40_000L, 5_000L,
        "LIVE", live.toString(), cartItem.toString()));
  }

  @Test
  void 옵션_콘텐츠_장바구니가_없으면_null로_둔다() {
    Order order = order(OrderSource.DIRECT, shop(item("머그")));

    OrderItemLine line = OrderCreatedEvents.from(order, Map.of()).items().get(0);

    assertThat(line.optionCombinationUuid()).isNull();
    assertThat(line.sourceContentUuid()).isNull();
    assertThat(line.cartItemUuid()).isNull();
    assertThat(line.purchaseChannel()).isEqualTo("PRODUCT_PAGE");
  }

  @Test
  void 상품이_여러_개면_첫_상품명_외_나머지_건수로_주문명을_만든다() {
    Order order = order(OrderSource.DIRECT, shop(item("울 니트"), item("머그")),
        shop(item("양말")));

    assertThat(OrderCreatedEvents.orderName(order)).isEqualTo("울 니트 외 2건");
  }

  @Test
  void 쿠폰을_적용한_쇼핑몰만_적용_쿠폰으로_남긴다() {
    OrderShop withCoupon = shop(item("울 니트"));
    OrderShop withoutCoupon = shop(item("머그"));
    CouponDiscount discount = new CouponDiscount(UUID.randomUUID(), UUID.randomUUID(),
        "1천원 할인", null, "FIXED", 1_000L, null, null, 0L, 1_000L);
    Order order = order(OrderSource.DIRECT, withCoupon, withoutCoupon);

    OrderCreatedEvent event = OrderCreatedEvents.from(order,
        Map.of(withCoupon.getOrderShopUuid(), discount));

    assertThat(event.coupons()).containsExactly(new AppliedCoupon(
        discount.userCouponUuid().toString(), discount.couponUuid().toString(),
        withCoupon.getShopUuid().toString(), 1_000L));
  }

  private static Order order(OrderSource source, OrderShop... shops) {
    return Order.create(UUID.randomUUID(), "idem-key", "ORD20261204100000123456", source, null,
        RECEIVER, List.of(shops), NOW);
  }

  private static OrderShop shop(OrderItem... items) {
    return OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, 0L, null, null, List.of(items));
  }

  private static OrderItem item(String name) {
    return OrderItem.create(UUID.randomUUID(), null, null, PurchaseSource.productPage(),
        new ProductSnapshot(name, null, null, null), 10_000L, 10_000L, 1, 0L);
  }
}
