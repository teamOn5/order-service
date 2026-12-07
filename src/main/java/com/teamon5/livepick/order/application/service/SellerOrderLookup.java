package com.teamon5.livepick.order.application.service;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import java.util.UUID;

// 판매자 조회와 같이 다른 쇼핑몰의 주문이거나 결제 전 주문이면 없는 주문으로 응답한다.
final class SellerOrderLookup {

  private SellerOrderLookup() {
  }

  static Order findPaidShopOrder(OrderRepository orderRepository, UUID shopUuid,
      UUID orderShopUuid) {
    return orderRepository.findByShopAndOrderShopUuid(shopUuid, orderShopUuid)
        .filter(found -> found.shop().getDeliveryStatus() != DeliveryStatus.BEFORE_PAYMENT)
        .flatMap(found -> orderRepository.findByOrderUuid(found.orderUuid()))
        .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
  }
}
