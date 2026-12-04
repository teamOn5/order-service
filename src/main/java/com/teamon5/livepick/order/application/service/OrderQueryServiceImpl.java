package com.teamon5.livepick.order.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.core.page.PageResult;
import com.teamon5.livepick.order.application.dto.AppliedCoupon;
import com.teamon5.livepick.order.application.dto.OrderDetail;
import com.teamon5.livepick.order.application.dto.OrderPeriod;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponInfo;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponQueryService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderQueryServiceImpl implements OrderQueryService {

  private final OrderRepository orderRepository;
  private final OrderCouponQueryService orderCouponQueryService;

  @Override
  public PageResult<Order> getMyOrders(UUID accountUuid, OrderStatus status, LocalDate from,
      LocalDate to, int page, int size) {
    requireAccount(accountUuid);
    OrderPeriod period = OrderPeriod.of(from, to);
    return orderRepository.findAllByAccount(accountUuid, status, period.from(), period.to(),
        page, size);
  }

  @Override
  public OrderDetail getMyOrder(UUID accountUuid, UUID orderUuid) {
    requireAccount(accountUuid);
    Order order = findOwnedOrder(accountUuid, orderUuid);
    return new OrderDetail(order, appliedCoupons(order));
  }

  // 다른 사람 주문의 존재 여부를 드러내지 않도록 소유자가 아니어도 404로 응답한다.
  private Order findOwnedOrder(UUID accountUuid, UUID orderUuid) {
    return orderRepository.findByOrderUuid(orderUuid)
        .filter(order -> order.getAccountUuid().equals(accountUuid))
        .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
  }

  private List<AppliedCoupon> appliedCoupons(Order order) {
    Map<Long, UUID> shopUuids = order.getShops().stream()
        .collect(Collectors.toMap(OrderShop::getId, OrderShop::getOrderShopUuid));
    return orderCouponQueryService.getCoupons(order.getId()).stream()
        .map(coupon -> toAppliedCoupon(coupon, shopUuids))
        .toList();
  }

  private static AppliedCoupon toAppliedCoupon(OrderCouponInfo coupon, Map<Long, UUID> shopUuids) {
    UUID orderShopUuid = coupon.orderShopId() == null ? null : shopUuids.get(coupon.orderShopId());
    return new AppliedCoupon(orderShopUuid, coupon.couponName(), coupon.issuerType(),
        coupon.discountType(), coupon.fixedDiscountAmount(), coupon.discountRate(),
        coupon.maxDiscountAmount(), coupon.minimumOrderAmount(), coupon.discountAmount());
  }

  private static void requireAccount(UUID accountUuid) {
    if (accountUuid == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
  }
}
