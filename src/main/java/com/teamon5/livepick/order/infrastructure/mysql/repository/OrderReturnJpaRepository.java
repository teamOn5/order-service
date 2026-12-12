package com.teamon5.livepick.order.infrastructure.mysql.repository;

import com.teamon5.livepick.order.domain.enums.ReturnStatus;
import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderReturnEntity;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderReturnJpaRepository extends JpaRepository<OrderReturnEntity, Long> {

  Optional<OrderReturnEntity> findByReturnUuid(UUID returnUuid);

  Optional<OrderReturnEntity> findFirstByOrderShopUuidAndStatusInOrderByIdDesc(UUID orderShopUuid,
      Collection<ReturnStatus> statuses);
}
