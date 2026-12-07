package com.teamon5.livepick.ordercoupon.infrastructure.mysql.repository;

import com.teamon5.livepick.ordercoupon.infrastructure.mysql.entity.OrderCouponEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderCouponJpaRepository extends JpaRepository<OrderCouponEntity, Long> {

  List<OrderCouponEntity> findAllByOrderIdOrderByIdAsc(Long orderId);
}
