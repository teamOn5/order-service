package com.teamon5.livepick.order.application.dto;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.application.client.dto.ProductInfo;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand.ItemCommand;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;

// 주문 요청 상품 한 줄과 서버에서 조회한 상품 정보다.
public record OrderLine(ItemCommand item, ProductInfo product) {

  public long lineAmount() {
    try {
      return Math.multiplyExact(product.salePrice(), item.quantity());
    } catch (ArithmeticException e) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDER_AMOUNT, e);
    }
  }
}
