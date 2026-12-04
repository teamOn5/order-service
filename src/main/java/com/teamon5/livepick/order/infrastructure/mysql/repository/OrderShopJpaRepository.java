package com.teamon5.livepick.order.infrastructure.mysql.repository;

import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderShopEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderShopJpaRepository extends JpaRepository<OrderShopEntity, Long> {

  List<OrderShopEntity> findAllByOrderIdInOrderByIdAsc(Collection<Long> orderIds);
}
