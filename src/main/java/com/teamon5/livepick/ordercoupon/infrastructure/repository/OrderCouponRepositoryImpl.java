package com.teamon5.livepick.ordercoupon.infrastructure.repository;

import com.teamon5.livepick.ordercoupon.domain.model.OrderCoupon;
import com.teamon5.livepick.ordercoupon.domain.repository.OrderCouponRepository;
import com.teamon5.livepick.ordercoupon.infrastructure.mysql.mapper.OrderCouponEntityMapper;
import com.teamon5.livepick.ordercoupon.infrastructure.mysql.repository.OrderCouponJpaRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class OrderCouponRepositoryImpl implements OrderCouponRepository {

  private final OrderCouponJpaRepository orderCouponJpaRepository;

  @Override
  public List<OrderCoupon> saveAll(List<OrderCoupon> coupons) {
    return orderCouponJpaRepository.saveAll(
            coupons.stream().map(OrderCouponEntityMapper::toEntity).toList())
        .stream()
        .map(OrderCouponEntityMapper::toDomain)
        .toList();
  }

  @Override
  public List<OrderCoupon> findAllByOrderId(Long orderId) {
    return orderCouponJpaRepository.findAllByOrderIdOrderByIdAsc(orderId).stream()
        .map(OrderCouponEntityMapper::toDomain)
        .toList();
  }
}
