package com.teamon5.livepick.order.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
public class OrderItem {

  private Long id;
  private final UUID orderItemUuid;
  private final UUID productUuid;
  private final UUID optionCombinationUuid;
  private final UUID cartItemUuid;
  private final PurchaseSource purchaseSource;
  private final ProductSnapshot product;
  private final long regularUnitPrice;
  private final long saleUnitPrice;
  private final int quantity;
  private final long regularAmount;
  private final long lineAmount;
  private final long couponDiscountAmount;
  private OrderItemStatus status;

  private OrderItem(UUID orderItemUuid, UUID productUuid, UUID optionCombinationUuid,
      UUID cartItemUuid, PurchaseSource purchaseSource, ProductSnapshot product,
      long regularUnitPrice, long saleUnitPrice, int quantity, long couponDiscountAmount) {
    validatePrice(regularUnitPrice, saleUnitPrice);
    validateQuantity(quantity);
    long regularAmount = multiply(regularUnitPrice, quantity);
    long lineAmount = multiply(saleUnitPrice, quantity);
    validateCouponDiscount(couponDiscountAmount, lineAmount);
    this.orderItemUuid = Objects.requireNonNull(orderItemUuid);
    this.productUuid = Objects.requireNonNull(productUuid);
    this.optionCombinationUuid = optionCombinationUuid;
    this.cartItemUuid = cartItemUuid;
    this.purchaseSource = Objects.requireNonNull(purchaseSource);
    this.product = Objects.requireNonNull(product);
    this.regularUnitPrice = regularUnitPrice;
    this.saleUnitPrice = saleUnitPrice;
    this.quantity = quantity;
    this.regularAmount = regularAmount;
    this.lineAmount = lineAmount;
    this.couponDiscountAmount = couponDiscountAmount;
  }

  public static OrderItem create(UUID productUuid, UUID optionCombinationUuid,
      UUID cartItemUuid, PurchaseSource purchaseSource, ProductSnapshot product,
      long regularUnitPrice, long saleUnitPrice, int quantity, long couponDiscountAmount) {
    OrderItem item = new OrderItem(UUID.randomUUID(), productUuid, optionCombinationUuid,
        cartItemUuid, purchaseSource, product, regularUnitPrice, saleUnitPrice, quantity,
        couponDiscountAmount);
    item.status = OrderItemStatus.ORDERED;
    return item;
  }

  public static OrderItem restore(Long id, UUID orderItemUuid, UUID productUuid,
      UUID optionCombinationUuid, UUID cartItemUuid, PurchaseSource purchaseSource,
      ProductSnapshot product, long regularUnitPrice, long saleUnitPrice, int quantity,
      long couponDiscountAmount, OrderItemStatus status) {
    OrderItem item = new OrderItem(orderItemUuid, productUuid, optionCombinationUuid,
        cartItemUuid, purchaseSource, product, regularUnitPrice, saleUnitPrice, quantity,
        couponDiscountAmount);
    item.id = id;
    item.status = Objects.requireNonNull(status);
    return item;
  }

  void changeStatus(OrderItemStatus status) {
    this.status = Objects.requireNonNull(status);
  }

  private static void validatePrice(long regularUnitPrice, long saleUnitPrice) {
    if (saleUnitPrice < 0 || regularUnitPrice < saleUnitPrice) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDER_ITEM_PRICE);
    }
  }

  private static void validateQuantity(int quantity) {
    if (quantity < 1) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDER_ITEM_QUANTITY);
    }
  }

  private static long multiply(long unitPrice, int quantity) {
    try {
      return Math.multiplyExact(unitPrice, quantity);
    } catch (ArithmeticException e) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDER_ITEM_PRICE, e);
    }
  }

  private static void validateCouponDiscount(long couponDiscountAmount, long lineAmount) {
    if (couponDiscountAmount < 0 || couponDiscountAmount > lineAmount) {
      throw new BusinessException(OrderErrorCode.INVALID_COUPON_DISCOUNT);
    }
  }
}
