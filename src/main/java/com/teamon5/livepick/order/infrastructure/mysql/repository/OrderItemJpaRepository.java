package com.teamon5.livepick.order.infrastructure.mysql.repository;

import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderItemEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderItemJpaRepository extends JpaRepository<OrderItemEntity, Long> {

  List<OrderItemEntity> findAllByOrderShopIdInOrderByIdAsc(Collection<Long> orderShopIds);
}
