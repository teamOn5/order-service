package com.teamon5.livepick.order.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
public class OrderShop {

  private static final int MAX_SHOP_NAME_LENGTH = 100;
  private static final int MAX_IMAGE_URL_LENGTH = 1000;
  private static final int MAX_DELIVERY_REQUEST_LENGTH = 255;

  private Long id;
  private final UUID orderShopUuid;
  private final UUID shopUuid;
  private final String shopName;
  private final String shopImageUrl;
  private final long regularAmount;
  private final long productAmount;
  private final long discountAmount;
  private final long deliveryFee;
  private final long paymentAmount;
  private final String deliveryPolicySnapshot;
  private final String deliveryRequest;
  private DeliveryStatus deliveryStatus;
  private final List<OrderItem> items;

  private OrderShop(UUID orderShopUuid, UUID shopUuid, String shopName, String shopImageUrl,
      long deliveryFee, String deliveryPolicySnapshot, String deliveryRequest,
      List<OrderItem> items) {
    validateSnapshot(shopName, shopImageUrl, deliveryRequest);
    validateDeliveryFee(deliveryFee);
    validateItems(items);
    this.orderShopUuid = Objects.requireNonNull(orderShopUuid);
    this.shopUuid = Objects.requireNonNull(shopUuid);
    this.shopName = shopName;
    this.shopImageUrl = shopImageUrl;
    this.items = List.copyOf(items);
    this.regularAmount = Amounts.sum(this.items, OrderItem::getRegularAmount);
    this.productAmount = Amounts.sum(this.items, OrderItem::getLineAmount);
    this.discountAmount = Amounts.sum(this.items, OrderItem::getCouponDiscountAmount);
    this.deliveryFee = deliveryFee;
    this.paymentAmount = Amounts.add(productAmount - discountAmount, deliveryFee);
    this.deliveryPolicySnapshot = deliveryPolicySnapshot;
    this.deliveryRequest = deliveryRequest;
  }

  public static OrderShop create(UUID shopUuid, String shopName, String shopImageUrl,
      long deliveryFee, String deliveryPolicySnapshot, String deliveryRequest,
      List<OrderItem> items) {
    OrderShop shop = new OrderShop(UUID.randomUUID(), shopUuid, shopName, shopImageUrl,
        deliveryFee, deliveryPolicySnapshot, deliveryRequest, items);
    shop.deliveryStatus = DeliveryStatus.BEFORE_PAYMENT;
    return shop;
  }

  public static OrderShop restore(Long id, UUID orderShopUuid, UUID shopUuid, String shopName,
      String shopImageUrl, long deliveryFee, String deliveryPolicySnapshot,
      String deliveryRequest, DeliveryStatus deliveryStatus, List<OrderItem> items) {
    OrderShop shop = new OrderShop(orderShopUuid, shopUuid, shopName, shopImageUrl, deliveryFee,
        deliveryPolicySnapshot, deliveryRequest, items);
    shop.id = id;
    shop.deliveryStatus = Objects.requireNonNull(deliveryStatus);
    return shop;
  }

  void changeStatus(OrderItemStatus itemStatus, DeliveryStatus deliveryStatus) {
    items.forEach(item -> item.changeStatus(itemStatus));
    this.deliveryStatus = Objects.requireNonNull(deliveryStatus);
  }

  // 판매자가 발송한 뒤(배송 중·완료·반품)에는 구매자가 바로 취소할 수 없다.
  public boolean isShippingStarted() {
    return deliveryStatus == DeliveryStatus.IN_DELIVERY
        || deliveryStatus == DeliveryStatus.DELIVERED
        || deliveryStatus == DeliveryStatus.RETURN_REQUESTED
        || deliveryStatus == DeliveryStatus.RETURNED;
  }

  void changeItemStatus(OrderItemStatus itemStatus) {
    items.forEach(item -> item.changeStatus(itemStatus));
  }

  private static void validateSnapshot(String shopName, String shopImageUrl,
      String deliveryRequest) {
    if (shopName == null || shopName.isBlank() || shopName.length() > MAX_SHOP_NAME_LENGTH
        || exceeds(shopImageUrl, MAX_IMAGE_URL_LENGTH)
        || exceeds(deliveryRequest, MAX_DELIVERY_REQUEST_LENGTH)) {
      throw new BusinessException(OrderErrorCode.INVALID_SHOP_SNAPSHOT);
    }
  }

  private static void validateDeliveryFee(long deliveryFee) {
    if (deliveryFee < 0) {
      throw new BusinessException(OrderErrorCode.INVALID_DELIVERY_FEE);
    }
  }

  private static void validateItems(List<OrderItem> items) {
    if (items == null || items.isEmpty()) {
      throw new BusinessException(OrderErrorCode.EMPTY_ORDER_ITEMS);
    }
  }

  private static boolean exceeds(String value, int maxLength) {
    return value != null && value.length() > maxLength;
  }
}
