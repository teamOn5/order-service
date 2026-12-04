package com.teamon5.livepick.ordercoupon.application.service;

import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponCommand;
import com.teamon5.livepick.ordercoupon.domain.enums.CouponIssuerType;
import com.teamon5.livepick.ordercoupon.domain.enums.DiscountType;
import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import com.teamon5.livepick.ordercoupon.domain.model.OrderCoupon;
import com.teamon5.livepick.ordercoupon.domain.repository.OrderCouponRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class OrderCouponCommandServiceImpl implements OrderCouponCommandService {

  private final OrderCouponRepository orderCouponRepository;

  @Override
  public void saveAppliedCoupons(Long orderId, List<OrderCouponCommand> coupons) {
    if (coupons.isEmpty()) {
      return;
    }
    orderCouponRepository.saveAll(coupons.stream()
        .map(coupon -> toOrderCoupon(orderId, coupon))
        .toList());
  }

  // coupon-service 회원 쿠폰은 모두 쇼핑몰 쿠폰이므로 발행 주체를 SELLER로 둔다.
  private static OrderCoupon toOrderCoupon(Long orderId, OrderCouponCommand command) {
    CouponDiscount coupon = command.discount();
    DiscountPolicy policy = new DiscountPolicy(DiscountType.valueOf(coupon.discountType()),
        coupon.fixedDiscountAmount(), coupon.discountRate(), coupon.maxDiscountAmount(),
        coupon.minimumOrderAmount());
    return OrderCoupon.create(orderId, command.orderShopId(), coupon.couponUuid(),
        coupon.userCouponUuid(), CouponIssuerType.SELLER, coupon.couponName(),
        coupon.couponDescription(), policy, coupon.discountAmount());
  }
}
