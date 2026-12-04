package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.application.client.dto.ShopInfo;
import com.teamon5.livepick.order.application.dto.OrderLine;
import com.teamon5.livepick.order.domain.model.OrderShop;
import java.util.List;

public interface OrderPricingService {

  // 쿠폰 적용 전 쇼핑몰 상품 금액이다. 쿠폰 최소 주문금액과 무료배송 기준의 비교 대상이다.
  long productAmount(List<OrderLine> lines);

  // 배송비를 정하고 쿠폰 할인액을 상품별로 나눠 쇼핑몰 주문을 만든다.
  OrderShop priceShop(ShopInfo shop, String deliveryRequest, List<OrderLine> lines,
      long couponDiscountAmount);
}
