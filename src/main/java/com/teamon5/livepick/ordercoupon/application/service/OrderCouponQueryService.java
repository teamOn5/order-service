package com.teamon5.livepick.ordercoupon.application.service;

import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponInfo;
import java.util.List;

public interface OrderCouponQueryService {

  List<OrderCouponInfo> getCoupons(Long orderId);
}
