package com.teamon5.livepick.order.application.service;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.application.client.dto.DeliveryFeePolicy;
import com.teamon5.livepick.order.application.client.dto.ProductInfo;
import com.teamon5.livepick.order.application.client.dto.ShopInfo;
import com.teamon5.livepick.order.application.dto.OrderLine;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.CouponDiscountAllocation;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class OrderPricingServiceImpl implements OrderPricingService {

  @Override
  public long productAmount(List<OrderLine> lines) {
    long total = 0L;
    for (OrderLine line : lines) {
      try {
        total = Math.addExact(total, line.lineAmount());
      } catch (ArithmeticException e) {
        throw new BusinessException(OrderErrorCode.INVALID_ORDER_AMOUNT, e);
      }
    }
    return total;
  }

  @Override
  public OrderShop priceShop(ShopInfo shop, String deliveryRequest, List<OrderLine> lines,
      long couponDiscountAmount) {
    DeliveryFeePolicy policy = shop.deliveryFeePolicy();
    List<Long> discounts = CouponDiscountAllocation.allocate(couponDiscountAmount,
        lines.stream().map(OrderLine::lineAmount).toList());
    List<OrderItem> items = new ArrayList<>();
    for (int i = 0; i < lines.size(); i++) {
      items.add(toItem(lines.get(i), discounts.get(i)));
    }
    return OrderShop.create(shop.shopUuid(), shop.shopName(), shop.shopImageUrl(),
        policy.feeFor(productAmount(lines)), policy.toSnapshot(), deliveryRequest, items);
  }

  private static OrderItem toItem(OrderLine line, long couponDiscountAmount) {
    ProductInfo product = line.product();
    return OrderItem.create(product.productUuid(), product.optionCombinationUuid(),
        line.item().cartItemUuid(), line.item().purchaseSource(),
        new ProductSnapshot(product.productName(), product.optionName(), product.summary(),
            product.imageUrl()),
        product.regularPrice(), product.salePrice(), line.item().quantity(),
        couponDiscountAmount);
  }
}
