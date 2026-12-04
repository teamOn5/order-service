package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponCommand;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandService;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishService;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderCommandServiceImpl implements OrderCommandService {

  private final OrderRepository orderRepository;
  private final OrderCouponCommandService orderCouponCommandService;
  private final OrderEventPublishService orderEventPublishService;

  @Override
  @Transactional(readOnly = true)
  public Optional<Order> findByIdempotencyKey(UUID accountUuid, String idempotencyKey) {
    return orderRepository.findByAccountAndIdempotencyKey(accountUuid, idempotencyKey);
  }

  @Override
  @Transactional
  public Order create(Order order, Map<UUID, CouponDiscount> couponsByOrderShop) {
    Order saved = orderRepository.save(order);
    orderCouponCommandService.saveAppliedCoupons(saved.getId(), saved.getShops().stream()
        .filter(shop -> couponsByOrderShop.containsKey(shop.getOrderShopUuid()))
        .map(shop -> new OrderCouponCommand(shop.getId(),
            couponsByOrderShop.get(shop.getOrderShopUuid())))
        .toList());
    orderEventPublishService.publish(OrderEventPayloads.created(saved, couponsByOrderShop));
    return saved;
  }
}
