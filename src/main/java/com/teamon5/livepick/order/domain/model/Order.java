package com.teamon5.livepick.order.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.Getter;

@Getter
public class Order {

  private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;
  private static final int MAX_ORDERER_NAME_LENGTH = 50;

  private Long id;
  private final UUID orderUuid;
  private final String orderNumber;
  private final UUID accountUuid;
  private final String idempotencyKey;
  private final OrderSource orderSource;
  private OrderStatus status;
  private final long totalRegularAmount;
  private final long totalProductAmount;
  private final long totalDiscountAmount;
  private final long totalDeliveryFee;
  private final long finalPaymentAmount;
  private long totalRefundedAmount;
  private final String ordererName;
  private final Receiver receiver;
  private final LocalDateTime orderedAt;
  private final List<OrderShop> shops;

  private Order(UUID orderUuid, String orderNumber, UUID accountUuid, String idempotencyKey,
      OrderSource orderSource, String ordererName, Receiver receiver, List<OrderShop> shops,
      LocalDateTime orderedAt) {
    validateIdempotencyKey(idempotencyKey);
    validateOrdererName(ordererName);
    validateShops(shops);
    validateCartItems(Objects.requireNonNull(orderSource), shops);
    this.orderUuid = Objects.requireNonNull(orderUuid);
    this.orderNumber = Objects.requireNonNull(orderNumber);
    this.accountUuid = Objects.requireNonNull(accountUuid);
    this.idempotencyKey = idempotencyKey;
    this.orderSource = orderSource;
    this.ordererName = ordererName;
    this.receiver = Objects.requireNonNull(receiver);
    this.shops = List.copyOf(shops);
    this.totalRegularAmount = Amounts.sum(this.shops, OrderShop::getRegularAmount);
    this.totalProductAmount = Amounts.sum(this.shops, OrderShop::getProductAmount);
    this.totalDiscountAmount = Amounts.sum(this.shops, OrderShop::getDiscountAmount);
    this.totalDeliveryFee = Amounts.sum(this.shops, OrderShop::getDeliveryFee);
    this.finalPaymentAmount = Amounts.sum(this.shops, OrderShop::getPaymentAmount);
    this.orderedAt = Objects.requireNonNull(orderedAt);
  }

  public static Order create(UUID accountUuid, String idempotencyKey, String orderNumber,
      OrderSource orderSource, String ordererName, Receiver receiver, List<OrderShop> shops,
      LocalDateTime now) {
    Order order = new Order(UUID.randomUUID(), orderNumber, accountUuid, idempotencyKey,
        orderSource, ordererName, receiver, shops, now);
    order.status = OrderStatus.CREATED;
    return order;
  }

  private static void validateIdempotencyKey(String idempotencyKey) {
    if (idempotencyKey == null || idempotencyKey.isBlank()
        || idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
      throw new BusinessException(OrderErrorCode.INVALID_IDEMPOTENCY_KEY);
    }
  }

  private static void validateOrdererName(String ordererName) {
    if (ordererName != null
        && (ordererName.isBlank() || ordererName.length() > MAX_ORDERER_NAME_LENGTH)) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDERER_INFO);
    }
  }

  private static void validateShops(List<OrderShop> shops) {
    if (shops == null || shops.isEmpty()) {
      throw new BusinessException(OrderErrorCode.EMPTY_ORDER_ITEMS);
    }
    Set<UUID> shopUuids = new HashSet<>();
    for (OrderShop shop : shops) {
      if (!shopUuids.add(shop.getShopUuid())) {
        throw new BusinessException(OrderErrorCode.DUPLICATE_ORDER_SHOP);
      }
    }
  }

  // 장바구니 주문은 결제 후 장바구니 항목을 지우는 키가 필요하고, 바로 구매에는 지울 항목이 없다.
  private static void validateCartItems(OrderSource orderSource, List<OrderShop> shops) {
    boolean requiresCartItem = orderSource == OrderSource.CART;
    boolean matches = shops.stream()
        .flatMap(shop -> shop.getItems().stream())
        .allMatch(item -> (item.getCartItemUuid() != null) == requiresCartItem);
    if (!matches) {
      throw new BusinessException(OrderErrorCode.INVALID_CART_ITEM);
    }
  }
}
