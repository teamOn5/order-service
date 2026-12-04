package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface OrderCommandService {

  Optional<Order> findByIdempotencyKey(UUID accountUuid, String idempotencyKey);

  // 주문·쇼핑몰별 주문·상품, 적용 쿠폰 스냅샷과 OrderCreated 이벤트를 한 트랜잭션에 저장한다.
  // couponsByOrderShop의 키는 쿠폰을 적용한 쇼핑몰 주문의 orderShopUuid다.
  // 같은 멱등키나 주문번호가 이미 있으면 DataIntegrityViolationException을 던진다.
  Order create(Order order, Map<UUID, CouponDiscount> couponsByOrderShop);
}
