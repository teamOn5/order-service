package com.teamon5.livepick.order.domain.model;

import com.teamon5.livepick.order.domain.enums.OrderSource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

final class OrderFixtures {

  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 10, 0);
  static final UUID ACCOUNT_UUID = UUID.randomUUID();
  static final Receiver RECEIVER = new Receiver("홍길동", "010-1234-5678", "06236",
      "서울시 강남구 테헤란로 1", "101호", "집", null);

  private OrderFixtures() {
  }

  static OrderItem item(long salePrice, int quantity, long couponDiscount) {
    return item(salePrice, quantity, couponDiscount, null);
  }

  static OrderItem item(long salePrice, int quantity, long couponDiscount, UUID cartItemUuid) {
    return OrderItem.create(UUID.randomUUID(), null, cartItemUuid, PurchaseSource.productPage(),
        new ProductSnapshot("상품", null, null, null), salePrice + 1_000L, salePrice, quantity,
        couponDiscount);
  }

  static OrderShop shop(long deliveryFee, OrderItem... items) {
    return OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, deliveryFee, null, null,
        List.of(items));
  }

  static Order directOrder(OrderShop... shops) {
    return Order.create(ACCOUNT_UUID, "idem-key-1", "ORD20261203000001", OrderSource.DIRECT,
        null, RECEIVER, List.of(shops), NOW);
  }
}
