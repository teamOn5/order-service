package com.teamon5.livepick.order.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.msa.common.event.order.AppliedCoupon;
import com.msa.common.event.order.OrderCanceledEvent;
import com.msa.common.event.order.OrderCreatedEvent;
import com.msa.common.event.order.OrderItemLine;
import com.msa.common.event.order.OrderPaidEvent;
import com.teamon5.livepick.order.domain.enums.CancelReason;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.enums.PurchaseChannel;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponInfo;
import com.teamon5.livepick.orderevent.application.dto.OrderCompletedEvent;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderEventPayloadsTest {

  private static final UUID SHOP_UUID = UUID.randomUUID();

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

    OrderCreatedEvent event = OrderEventPayloads.created(order, Map.of());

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

    OrderItemLine line = OrderEventPayloads.created(order, Map.of()).items().get(0);

    assertThat(line.optionCombinationUuid()).isNull();
    assertThat(line.sourceContentUuid()).isNull();
    assertThat(line.cartItemUuid()).isNull();
    assertThat(line.purchaseChannel()).isEqualTo("PRODUCT_PAGE");
  }

  @Test
  void 상품이_여러_개면_첫_상품명_외_나머지_건수로_주문명을_만든다() {
    Order order = order(OrderSource.DIRECT, shop(item("울 니트"), item("머그")),
        shop(item("양말")));

    assertThat(OrderEventPayloads.orderName(order)).isEqualTo("울 니트 외 2건");
  }

  @Test
  void 쿠폰을_적용한_쇼핑몰만_적용_쿠폰으로_남긴다() {
    OrderShop withCoupon = shop(item("울 니트"));
    OrderShop withoutCoupon = shop(item("머그"));
    CouponDiscount discount = new CouponDiscount(UUID.randomUUID(), UUID.randomUUID(),
        "1천원 할인", null, "FIXED", 1_000L, null, null, 0L, 1_000L);
    Order order = order(OrderSource.DIRECT, withCoupon, withoutCoupon);

    OrderCreatedEvent event = OrderEventPayloads.created(order,
        Map.of(withCoupon.getOrderShopUuid(), discount));

    assertThat(event.coupons()).containsExactly(new AppliedCoupon(
        discount.userCouponUuid().toString(), discount.couponUuid().toString(),
        withCoupon.getShopUuid().toString(), 1_000L));
  }

  @Test
  void 결제_완료_이벤트에_결제_정보와_저장된_적용_쿠폰을_담는다() {
    Order order = storedOrder(OrderStatus.PAID, NOW.plusMinutes(1), null);
    UUID paymentUuid = UUID.randomUUID();
    OrderCouponInfo shopCoupon = couponInfo(20L, 1_000L);
    OrderCouponInfo platformCoupon = couponInfo(null, 500L);

    OrderPaidEvent event = OrderEventPayloads.paid(order, paymentUuid,
        List.of(shopCoupon, platformCoupon));

    assertThat(event.orderUuid()).isEqualTo(order.getOrderUuid().toString());
    assertThat(event.paymentUuid()).isEqualTo(paymentUuid.toString());
    assertThat(event.paidAmount()).isEqualTo(order.getFinalPaymentAmount());
    assertThat(event.paidAt())
        .isEqualTo(NOW.plusMinutes(1).atZone(ZoneId.systemDefault()).toInstant());
    assertThat(event.items()).hasSize(1);
    assertThat(event.coupons()).containsExactly(
        new AppliedCoupon(shopCoupon.issuedCouponUuid().toString(),
            shopCoupon.couponUuid().toString(), SHOP_UUID.toString(), 1_000L),
        new AppliedCoupon(platformCoupon.issuedCouponUuid().toString(),
            platformCoupon.couponUuid().toString(), null, 500L));
  }

  @Test
  void 결제_실패_취소는_전체_상품과_쿠폰을_되돌리고_환불액은_0이다() {
    Order order = storedOrder(OrderStatus.CANCELED, null, NOW.plusMinutes(2));
    OrderCouponInfo coupon = couponInfo(20L, 1_000L);

    OrderCanceledEvent event = OrderEventPayloads.paymentFailed(order, List.of(coupon));

    assertThat(event.cancelType()).isEqualTo("FULL");
    assertThat(event.wasPaid()).isFalse();
    assertThat(event.refundedAmount()).isZero();
    assertThat(event.reason()).isEqualTo("PAYMENT_FAILED");
    assertThat(event.cancelRequestUuid()).isNull();
    assertThat(event.canceledItems()).hasSize(1);
    assertThat(event.restoredCoupons()).extracting(AppliedCoupon::issuedCouponUuid)
        .containsExactly(coupon.issuedCouponUuid().toString());
    assertThat(event.canceledAt())
        .isEqualTo(NOW.plusMinutes(2).atZone(ZoneId.systemDefault()).toInstant());
  }

  @Test
  void 결제_만료_취소는_결제_전_취소로_환불액_0이다() {
    Order order = storedOrder(OrderStatus.CANCELED, null, NOW.plusMinutes(2));

    OrderCanceledEvent event = OrderEventPayloads.paymentExpired(order, List.of());

    assertThat(event.reason()).isEqualTo("PAYMENT_EXPIRED");
    assertThat(event.wasPaid()).isFalse();
    assertThat(event.refundedAmount()).isZero();
    assertThat(event.cancelRequestUuid()).isNull();
  }

  @Test
  void 취소_확정은_요청_사유와_요청_UUID와_실제_환불액을_담는다() {
    Order order = storedOrder(OrderStatus.CANCELED, NOW.plusMinutes(1), NOW.plusMinutes(2));
    UUID cancelRequestUuid = UUID.randomUUID();
    OrderCouponInfo coupon = couponInfo(20L, 1_000L);

    OrderCanceledEvent event = OrderEventPayloads.cancelConfirmed(order, List.of(coupon),
        9_000L, CancelReason.SELLER_REQUEST, cancelRequestUuid);

    assertThat(event.cancelType()).isEqualTo("FULL");
    assertThat(event.wasPaid()).isTrue();
    assertThat(event.refundedAmount()).isEqualTo(9_000L);
    assertThat(event.reason()).isEqualTo("SELLER_REQUEST");
    assertThat(event.cancelRequestUuid()).isEqualTo(cancelRequestUuid.toString());
    assertThat(event.canceledItems()).hasSize(1);
    assertThat(event.restoredCoupons()).hasSize(1);
  }

  @Test
  void 구매_확정_이벤트에_확정_주체와_전체_상품과_확정_시각을_담는다() {
    Order order = storedOrder(OrderStatus.COMPLETED, NOW.plusMinutes(1), null);

    OrderCompletedEvent event = OrderEventPayloads.completed(order, OrderEventPayloads.BUYER);

    assertThat(event.eventType()).isEqualTo("OrderCompleted");
    assertThat(event.aggregateUuid()).isEqualTo(order.getOrderUuid().toString());
    assertThat(event.orderNumber()).isEqualTo("ORD1");
    assertThat(event.accountUuid()).isEqualTo(order.getAccountUuid().toString());
    assertThat(event.completedBy()).isEqualTo("BUYER");
    assertThat(event.items()).hasSize(1);
    assertThat(event.completedAt())
        .isEqualTo(NOW.plusDays(9).atZone(ZoneId.systemDefault()).toInstant());
  }

  private static Order storedOrder(OrderStatus status, LocalDateTime paidAt,
      LocalDateTime canceledAt) {
    OrderItem item = OrderItem.restore(30L, UUID.randomUUID(), UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("머그", null, null, null), 10_000L,
        10_000L, 1, 1_000L, OrderItemStatus.ORDERED);
    OrderShop shop = OrderShop.restore(20L, UUID.randomUUID(), SHOP_UUID, "쇼핑몰", null, 0L,
        null, null, DeliveryStatus.BEFORE_PAYMENT, List.of(item));
    return Order.restore(10L, UUID.randomUUID(), "ORD1", UUID.randomUUID(), "idem",
        OrderSource.DIRECT, status, null, null, null, 0L, null, RECEIVER, List.of(shop), NOW,
        paidAt, canceledAt, status == OrderStatus.COMPLETED ? NOW.plusDays(9) : null, 0L);
  }

  private static OrderCouponInfo couponInfo(Long orderShopId, long discountAmount) {
    return new OrderCouponInfo(orderShopId, "쿠폰", "SELLER", "FIXED", discountAmount, null,
        null, 0L, discountAmount, "RESERVED", UUID.randomUUID(), UUID.randomUUID());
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
