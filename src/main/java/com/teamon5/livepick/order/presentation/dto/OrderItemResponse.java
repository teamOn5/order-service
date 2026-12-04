package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.enums.PurchaseChannel;
import com.teamon5.livepick.order.domain.model.OrderItem;
import java.util.UUID;

public record OrderItemResponse(
    UUID orderItemId,
    UUID productId,
    UUID optionCombinationId,
    String productName,
    String optionName,
    String imageUrl,
    PurchaseChannel purchaseChannel,
    UUID contentId,
    String contentTitle,
    long regularUnitPrice,
    long saleUnitPrice,
    int quantity,
    long lineAmount,
    long couponDiscountAmount,
    OrderItemStatus status) {

  public static OrderItemResponse from(OrderItem item) {
    return new OrderItemResponse(item.getOrderItemUuid(), item.getProductUuid(),
        item.getOptionCombinationUuid(), item.getProduct().name(), item.getProduct().optionName(),
        item.getProduct().imageUrl(), item.getPurchaseSource().channel(),
        item.getPurchaseSource().contentUuid(), item.getPurchaseSource().contentTitle(),
        item.getRegularUnitPrice(), item.getSaleUnitPrice(), item.getQuantity(),
        item.getLineAmount(), item.getCouponDiscountAmount(), item.getStatus());
  }
}
