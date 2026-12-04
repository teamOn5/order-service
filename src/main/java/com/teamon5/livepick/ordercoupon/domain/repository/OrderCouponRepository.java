package com.teamon5.livepick.ordercoupon.domain.repository;

import com.teamon5.livepick.ordercoupon.domain.model.OrderCoupon;
import java.util.List;

public interface OrderCouponRepository {

  List<OrderCoupon> saveAll(List<OrderCoupon> coupons);

  List<OrderCoupon> findAllByOrderId(Long orderId);
}
