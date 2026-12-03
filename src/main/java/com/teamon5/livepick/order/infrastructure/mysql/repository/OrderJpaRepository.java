package com.teamon5.livepick.order.infrastructure.mysql.repository;

import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderJpaRepository extends JpaRepository<OrderEntity, Long> {

  Optional<OrderEntity> findByOrderUuid(UUID orderUuid);
}
