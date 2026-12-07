package com.teamon5.livepick.order.application.dto;

import com.teamon5.livepick.order.domain.model.Order;
import java.util.List;

public record OrderDetail(Order order, List<AppliedCoupon> coupons) {
}
