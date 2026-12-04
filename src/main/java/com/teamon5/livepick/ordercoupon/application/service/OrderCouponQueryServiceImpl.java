package com.teamon5.livepick.ordercoupon.application.service;

import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponInfo;
import com.teamon5.livepick.ordercoupon.domain.repository.OrderCouponRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderCouponQueryServiceImpl implements OrderCouponQueryService {

  private final OrderCouponRepository orderCouponRepository;

  @Override
  public List<OrderCouponInfo> getCoupons(Long orderId) {
    return orderCouponRepository.findAllByOrderId(orderId).stream()
        .map(OrderCouponInfo::from)
        .toList();
  }
}
