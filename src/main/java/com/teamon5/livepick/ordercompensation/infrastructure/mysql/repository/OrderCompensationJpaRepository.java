package com.teamon5.livepick.ordercompensation.infrastructure.mysql.repository;

import com.teamon5.livepick.ordercompensation.infrastructure.mysql.entity.OrderCompensationEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderCompensationJpaRepository
    extends JpaRepository<OrderCompensationEntity, Long> {

  Optional<OrderCompensationEntity> findByCompensationUuid(UUID compensationUuid);
}
