package com.teamon5.livepick.order.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.CancelReason;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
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
  private OrderStatus statusBeforeCancel;
  private UUID cancelRequestUuid;
  private CancelReason cancelReason;
  private final long totalRegularAmount;
  private final long totalProductAmount;
  private final long totalDiscountAmount;
  private final long totalDeliveryFee;
  private final long finalPaymentAmount;
  private long totalRefundedAmount;
  private final String ordererName;
  private final Receiver receiver;
  private final LocalDateTime orderedAt;
  private LocalDateTime paidAt;
  private LocalDateTime canceledAt;
  private LocalDateTime completedAt;
  private final List<OrderShop> shops;
  private Long version;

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
    return create(UUID.randomUUID(), accountUuid, idempotencyKey, orderNumber, orderSource,
        ordererName, receiver, shops, now);
  }

  // 주문 저장 전에 외부 예약을 이 orderUuid로 먼저 잡을 때 쓴다.
  public static Order create(UUID orderUuid, UUID accountUuid, String idempotencyKey,
      String orderNumber, OrderSource orderSource, String ordererName, Receiver receiver,
      List<OrderShop> shops, LocalDateTime now) {
    Order order = new Order(orderUuid, orderNumber, accountUuid, idempotencyKey,
        orderSource, ordererName, receiver, shops, now);
    order.status = OrderStatus.CREATED;
    return order;
  }

  // 저장 전에 주문번호가 다른 주문과 겹치면 같은 주문(같은 orderUuid로 잡은 예약)을 새 번호로 다시 만든다.
  public Order renumber(String orderNumber) {
    if (id != null) {
      throw new IllegalStateException("저장된 주문은 주문번호를 바꿀 수 없습니다.");
    }
    Order order = new Order(orderUuid, orderNumber, accountUuid, idempotencyKey, orderSource,
        ordererName, receiver, shops, orderedAt);
    order.status = status;
    return order;
  }

  public static Order restore(Long id, UUID orderUuid, String orderNumber, UUID accountUuid,
      String idempotencyKey, OrderSource orderSource, OrderStatus status,
      OrderStatus statusBeforeCancel, UUID cancelRequestUuid, CancelReason cancelReason,
      long totalRefundedAmount, String ordererName, Receiver receiver, List<OrderShop> shops,
      LocalDateTime orderedAt, LocalDateTime paidAt, LocalDateTime canceledAt, Long version) {
    return restore(id, orderUuid, orderNumber, accountUuid, idempotencyKey, orderSource, status,
        statusBeforeCancel, cancelRequestUuid, cancelReason, totalRefundedAmount, ordererName,
        receiver, shops, orderedAt, paidAt, canceledAt, null, version);
  }

  public static Order restore(Long id, UUID orderUuid, String orderNumber, UUID accountUuid,
      String idempotencyKey, OrderSource orderSource, OrderStatus status,
      OrderStatus statusBeforeCancel, UUID cancelRequestUuid, CancelReason cancelReason,
      long totalRefundedAmount, String ordererName, Receiver receiver, List<OrderShop> shops,
      LocalDateTime orderedAt, LocalDateTime paidAt, LocalDateTime canceledAt,
      LocalDateTime completedAt, Long version) {
    Order order = new Order(orderUuid, orderNumber, accountUuid, idempotencyKey, orderSource,
        ordererName, receiver, shops, orderedAt);
    order.id = id;
    order.status = Objects.requireNonNull(status);
    order.statusBeforeCancel = statusBeforeCancel;
    order.cancelRequestUuid = cancelRequestUuid;
    order.cancelReason = cancelReason;
    order.totalRefundedAmount = totalRefundedAmount;
    order.paidAt = paidAt;
    order.canceledAt = canceledAt;
    order.completedAt = completedAt;
    order.version = version;
    return order;
  }

  // 취소 요청 중에 승인이 먼저 오면 payment가 이어서 환불하므로, 취소 요청 상태를 유지하고 복귀 지점만 PAID로 바꾼다.
  public void markPaid(LocalDateTime now) {
    if (status == OrderStatus.CREATED) {
      status = OrderStatus.PAID;
      shops.forEach(shop -> shop.changeStatus(OrderItemStatus.PAID,
          DeliveryStatus.READY_FOR_SHIPPING));
    } else if (isCancelRequestedFrom(OrderStatus.CREATED)) {
      statusBeforeCancel = OrderStatus.PAID;
    } else {
      throw new BusinessException(OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
    }
    this.paidAt = Objects.requireNonNull(now);
  }

  public void requestCancel(UUID cancelRequestUuid, CancelReason cancelReason) {
    if (status == OrderStatus.CANCEL_REQUESTED) {
      throw new BusinessException(OrderErrorCode.CANCEL_ALREADY_REQUESTED);
    }
    if (status != OrderStatus.CREATED && status != OrderStatus.PAID) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
    }
    if (shops.stream().anyMatch(OrderShop::isShippingStarted)) {
      throw new BusinessException(OrderErrorCode.DELIVERY_ALREADY_STARTED);
    }
    this.statusBeforeCancel = status;
    this.cancelRequestUuid = Objects.requireNonNull(cancelRequestUuid);
    this.cancelReason = Objects.requireNonNull(cancelReason);
    this.status = OrderStatus.CANCEL_REQUESTED;
    shops.forEach(shop -> shop.changeItemStatus(OrderItemStatus.CANCEL_REQUESTED));
  }

  // 결제가 끝난(PAID) 주문만 배송을 진행한다. 취소 요청 중이거나 취소된 주문은 발송할 수 없다.
  public OrderShop updateDelivery(UUID orderShopUuid, DeliveryStatus target,
      String courierCompany, String trackingNumber, LocalDateTime now) {
    if (status != OrderStatus.PAID) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
    }
    OrderShop shop = findShop(orderShopUuid);
    shop.updateDelivery(target, courierCompany, trackingNumber, now);
    return shop;
  }

  // 반품은 결제된 주문의 배송이 끝난 뒤, 구매 확정 전에만 신청할 수 있다.
  // 여러 쇼핑몰 주문은 부분 환불이 되므로 4-1 결정 전까지 막는다.
  public OrderShop requestReturn(UUID orderShopUuid) {
    OrderShop shop = findShop(orderShopUuid);
    if (shops.size() > 1) {
      throw new BusinessException(OrderErrorCode.MULTI_SHOP_ORDER_RETURN_NOT_SUPPORTED);
    }
    if (status != OrderStatus.PAID || shop.getDeliveryStatus() != DeliveryStatus.DELIVERED) {
      throw new BusinessException(OrderErrorCode.RETURN_NOT_AVAILABLE);
    }
    shop.changeStatus(OrderItemStatus.RETURN_REQUESTED, DeliveryStatus.RETURN_REQUESTED);
    return shop;
  }

  public void rejectReturn(UUID orderShopUuid) {
    findReturnRequestedShop(orderShopUuid)
        .changeStatus(OrderItemStatus.PAID, DeliveryStatus.DELIVERED);
  }

  // 승인하면 결제액 전부의 환불을 취소 요청으로 넘긴다. 배송·상품은 환불이 끝날 때까지 반품 요청 상태로 둔다.
  public void approveReturn(UUID orderShopUuid, UUID cancelRequestUuid) {
    findReturnRequestedShop(orderShopUuid);
    this.statusBeforeCancel = status;
    this.cancelRequestUuid = Objects.requireNonNull(cancelRequestUuid);
    this.cancelReason = CancelReason.SELLER_APPROVED_RETURN;
    this.status = OrderStatus.CANCEL_REQUESTED;
  }

  public boolean isReturnCancelRequested() {
    return status == OrderStatus.CANCEL_REQUESTED
        && cancelReason == CancelReason.SELLER_APPROVED_RETURN;
  }

  // 결제 실패·미결제 만료는 취소 요청 없이 오거나, 결제 전 취소 요청과 겹쳐 올 수 있다.
  public void cancelUnpaid(LocalDateTime now) {
    if (wasPaid() || (status != OrderStatus.CREATED && status != OrderStatus.CANCEL_REQUESTED)) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
    }
    cancel(now);
  }

  // 환불액은 payment가 실제로 돌려준 금액이다. 결제 전 취소면 0이다.
  public void confirmCancel(UUID cancelRequestUuid, long refundedAmount, LocalDateTime now) {
    verifyCancelRequest(cancelRequestUuid);
    if (refundedAmount < 0 || refundedAmount > remainingPaidAmount()) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDER_AMOUNT);
    }
    this.totalRefundedAmount += refundedAmount;
    cancel(now);
  }

  // 반품 환불이 실패하면 판매자가 다시 승인할 수 있게 반품 요청 상태로 둔다.
  public void revertCancelRequest(UUID cancelRequestUuid) {
    verifyCancelRequest(cancelRequestUuid);
    if (isReturnCancelRequested()) {
      this.status = statusBeforeCancel;
      clearCancelRequest();
      return;
    }
    boolean paid = statusBeforeCancel == OrderStatus.PAID;
    shops.forEach(shop -> shop.changeStatus(
        paid ? OrderItemStatus.PAID : OrderItemStatus.ORDERED,
        paid ? DeliveryStatus.READY_FOR_SHIPPING : DeliveryStatus.BEFORE_PAYMENT));
    this.status = statusBeforeCancel;
    clearCancelRequest();
  }

  // 구매 확정은 결제가 끝나고 모든 쇼핑몰 묶음의 배송이 완료된 주문만 할 수 있다. 확정 후에는 취소·반품할 수 없다.
  public void complete(LocalDateTime now) {
    if (status != OrderStatus.PAID) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
    }
    if (!shops.stream().allMatch(shop -> shop.getDeliveryStatus() == DeliveryStatus.DELIVERED)) {
      throw new BusinessException(OrderErrorCode.DELIVERY_NOT_COMPLETED);
    }
    this.status = OrderStatus.COMPLETED;
    this.completedAt = Objects.requireNonNull(now);
  }

  public boolean isCompleted() {
    return status == OrderStatus.COMPLETED;
  }

  // 전체 취소 시 환불을 요청할 금액이다. 결제 전이면 0, 결제 후면 아직 환불하지 않은 결제액 전부다.
  public long remainingPaidAmount() {
    return wasPaid() ? finalPaymentAmount - totalRefundedAmount : 0L;
  }

  public boolean wasPaid() {
    return paidAt != null;
  }

  private void cancel(LocalDateTime now) {
    if (isReturnCancelRequested()) {
      shops.forEach(shop -> shop.changeStatus(OrderItemStatus.REFUNDED, DeliveryStatus.RETURNED));
    } else {
      shops.forEach(shop -> shop.changeStatus(OrderItemStatus.CANCELED, DeliveryStatus.CANCELED));
    }
    this.status = OrderStatus.CANCELED;
    this.canceledAt = Objects.requireNonNull(now);
    clearCancelRequest();
  }

  private OrderShop findShop(UUID orderShopUuid) {
    return shops.stream()
        .filter(candidate -> candidate.getOrderShopUuid().equals(orderShopUuid))
        .findFirst()
        .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
  }

  private OrderShop findReturnRequestedShop(UUID orderShopUuid) {
    OrderShop shop = findShop(orderShopUuid);
    if (status != OrderStatus.PAID || shop.getDeliveryStatus() != DeliveryStatus.RETURN_REQUESTED) {
      throw new BusinessException(OrderErrorCode.INVALID_RETURN_STATUS_TRANSITION);
    }
    return shop;
  }

  private void verifyCancelRequest(UUID cancelRequestUuid) {
    if (status != OrderStatus.CANCEL_REQUESTED) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
    }
    if (!this.cancelRequestUuid.equals(cancelRequestUuid)) {
      throw new BusinessException(OrderErrorCode.CANCEL_REQUEST_MISMATCH);
    }
  }

  private boolean isCancelRequestedFrom(OrderStatus before) {
    return status == OrderStatus.CANCEL_REQUESTED && statusBeforeCancel == before;
  }

  private void clearCancelRequest() {
    this.statusBeforeCancel = null;
    this.cancelRequestUuid = null;
    this.cancelReason = null;
  }

  // 주문 생성은 외부 조회·예약 전에 키부터 확인하므로 공개한다.
  public static void validateIdempotencyKey(String idempotencyKey) {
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
