package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.orderevent.application.dto.AppliedCoupon;
import com.teamon5.livepick.orderevent.application.dto.OrderCreatedEvent;
import com.teamon5.livepick.orderevent.application.dto.OrderItemLine;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

// 저장한 주문을 docs/order_event_contract.md 2-1 OrderCreated payload로 바꾼다.
final class OrderCreatedEvents {

  private OrderCreatedEvents() {
  }

  static OrderCreatedEvent from(Order order, Map<UUID, CouponDiscount> couponsByOrderShop) {
    List<OrderItemLine> items = order.getShops().stream()
        .flatMap(shop -> shop.getItems().stream().map(item -> itemLine(shop, item)))
        .toList();
    List<AppliedCoupon> coupons = order.getShops().stream()
        .filter(shop -> couponsByOrderShop.containsKey(shop.getOrderShopUuid()))
        .map(shop -> appliedCoupon(shop, couponsByOrderShop.get(shop.getOrderShopUuid())))
        .toList();
    return new OrderCreatedEvent(order.getOrderUuid().toString(), order.getOrderNumber(),
        order.getAccountUuid().toString(), order.getOrderSource().name(), orderName(order),
        order.getTotalProductAmount(), order.getTotalDiscountAmount(),
        order.getTotalDeliveryFee(), order.getFinalPaymentAmount(), items, coupons,
        order.getOrderedAt().atZone(ZoneId.systemDefault()).toInstant());
  }

  // PG 결제창에 보이는 이름이다. 예: "울 니트 외 2건"
  static String orderName(Order order) {
    List<OrderItem> items = order.getShops().stream()
        .flatMap(shop -> shop.getItems().stream())
        .toList();
    String first = items.get(0).getProduct().name();
    return items.size() == 1 ? first : first + " 외 " + (items.size() - 1) + "건";
  }

  private static OrderItemLine itemLine(OrderShop shop, OrderItem item) {
    return new OrderItemLine(item.getOrderItemUuid().toString(), shop.getShopUuid().toString(),
        item.getProductUuid().toString(), text(item.getOptionCombinationUuid()),
        item.getQuantity(), item.getSaleUnitPrice(), item.getLineAmount(),
        item.getCouponDiscountAmount(), item.getPurchaseSource().channel().name(),
        text(item.getPurchaseSource().contentUuid()), text(item.getCartItemUuid()));
  }

  private static AppliedCoupon appliedCoupon(OrderShop shop, CouponDiscount discount) {
    return new AppliedCoupon(discount.userCouponUuid().toString(),
        discount.couponUuid().toString(), shop.getShopUuid().toString(),
        discount.discountAmount());
  }

  private static String text(UUID uuid) {
    return Objects.toString(uuid, null);
  }
}
