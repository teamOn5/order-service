package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponInfo;
import com.teamon5.livepick.orderevent.application.dto.AppliedCoupon;
import com.teamon5.livepick.orderevent.application.dto.OrderCancelRequestedEvent;
import com.teamon5.livepick.orderevent.application.dto.OrderCanceledEvent;
import com.teamon5.livepick.orderevent.application.dto.OrderCreatedEvent;
import com.teamon5.livepick.orderevent.application.dto.OrderDeliveryUpdatedEvent;
import com.teamon5.livepick.orderevent.application.dto.OrderItemLine;
import com.teamon5.livepick.orderevent.application.dto.OrderPaidEvent;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

// 주문을 docs/order_event_contract.md 2장 payload로 바꾼다.
final class OrderEventPayloads {

  static final String FULL_CANCEL = "FULL";
  static final String PAYMENT_FAILED = "PAYMENT_FAILED";
  static final String BUYER = "BUYER";
  static final String BUYER_REQUEST = "BUYER_REQUEST";
  static final String SELLER = "SELLER";
  static final String SELLER_REQUEST = "SELLER_REQUEST";

  private OrderEventPayloads() {
  }

  static OrderCreatedEvent created(Order order, Map<UUID, CouponDiscount> couponsByOrderShop) {
    List<AppliedCoupon> coupons = order.getShops().stream()
        .filter(shop -> couponsByOrderShop.containsKey(shop.getOrderShopUuid()))
        .map(shop -> appliedCoupon(shop, couponsByOrderShop.get(shop.getOrderShopUuid())))
        .toList();
    return new OrderCreatedEvent(order.getOrderUuid().toString(), order.getOrderNumber(),
        order.getAccountUuid().toString(), order.getOrderSource().name(), orderName(order),
        order.getTotalProductAmount(), order.getTotalDiscountAmount(),
        order.getTotalDeliveryFee(), order.getFinalPaymentAmount(), itemLines(order), coupons,
        instant(order.getOrderedAt()));
  }

  static OrderPaidEvent paid(Order order, UUID paymentUuid, List<OrderCouponInfo> coupons) {
    return new OrderPaidEvent(order.getOrderUuid().toString(), order.getOrderNumber(),
        order.getAccountUuid().toString(), paymentUuid.toString(),
        order.getFinalPaymentAmount(), itemLines(order), appliedCoupons(order, coupons),
        instant(order.getPaidAt()));
  }

  // 결제 실패는 결제 전 전체 취소라 모든 상품·쿠폰을 되돌리고 환불액은 0이다.
  static OrderCanceledEvent paymentFailed(Order order, List<OrderCouponInfo> coupons) {
    return new OrderCanceledEvent(order.getOrderUuid().toString(), order.getOrderNumber(),
        order.getAccountUuid().toString(), FULL_CANCEL, false, itemLines(order),
        appliedCoupons(order, coupons), 0L, PAYMENT_FAILED, null,
        instant(order.getCanceledAt()));
  }

  // 구매자 전체 취소 요청이다. 환불 요청 금액은 결제 전이면 0, 결제 후면 남은 결제액 전부다.
  static OrderCancelRequestedEvent buyerCancelRequested(Order order, String reasonDetail,
      LocalDateTime requestedAt) {
    return fullCancelRequested(order, BUYER, BUYER_REQUEST, reasonDetail, requestedAt);
  }

  static OrderCancelRequestedEvent sellerCancelRequested(Order order, String reasonDetail,
      LocalDateTime requestedAt) {
    return fullCancelRequested(order, SELLER, SELLER_REQUEST, reasonDetail, requestedAt);
  }

  private static OrderCancelRequestedEvent fullCancelRequested(Order order, String requestedBy,
      String reason, String reasonDetail, LocalDateTime requestedAt) {
    List<String> orderItemUuids = order.getShops().stream()
        .flatMap(shop -> shop.getItems().stream())
        .map(item -> item.getOrderItemUuid().toString())
        .toList();
    return new OrderCancelRequestedEvent(order.getOrderUuid().toString(),
        order.getCancelRequestUuid().toString(), order.getAccountUuid().toString(), FULL_CANCEL,
        orderItemUuids, order.remainingPaidAmount(), requestedBy, reason, reasonDetail,
        instant(requestedAt));
  }

  static OrderDeliveryUpdatedEvent deliveryUpdated(Order order, OrderShop shop,
      LocalDateTime updatedAt) {
    return new OrderDeliveryUpdatedEvent(order.getOrderUuid().toString(),
        shop.getOrderShopUuid().toString(), shop.getShopUuid().toString(),
        order.getAccountUuid().toString(), shop.getDeliveryStatus().name(),
        shop.getShipment().courierCompany(), shop.getShipment().trackingNumber(),
        shop.getItems().stream().map(item -> item.getOrderItemUuid().toString()).toList(),
        instant(updatedAt));
  }

  // PG 결제창에 보이는 이름이다. 예: "울 니트 외 2건"
  static String orderName(Order order) {
    List<OrderItem> items = order.getShops().stream()
        .flatMap(shop -> shop.getItems().stream())
        .toList();
    String first = items.get(0).getProduct().name();
    return items.size() == 1 ? first : first + " 외 " + (items.size() - 1) + "건";
  }

  private static List<OrderItemLine> itemLines(Order order) {
    return order.getShops().stream()
        .flatMap(shop -> shop.getItems().stream().map(item -> itemLine(shop, item)))
        .toList();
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

  // 쇼핑몰 주문에 걸리지 않은 쿠폰(플랫폼 쿠폰)은 shopUuid가 null이다.
  private static List<AppliedCoupon> appliedCoupons(Order order, List<OrderCouponInfo> coupons) {
    Map<Long, UUID> shopUuids = order.getShops().stream()
        .collect(Collectors.toMap(OrderShop::getId, OrderShop::getShopUuid));
    return coupons.stream()
        .map(coupon -> new AppliedCoupon(coupon.issuedCouponUuid().toString(),
            coupon.couponUuid().toString(),
            coupon.orderShopId() == null ? null : text(shopUuids.get(coupon.orderShopId())),
            coupon.discountAmount()))
        .toList();
  }

  private static Instant instant(LocalDateTime time) {
    return time.atZone(ZoneId.systemDefault()).toInstant();
  }

  private static String text(UUID uuid) {
    return Objects.toString(uuid, null);
  }
}
