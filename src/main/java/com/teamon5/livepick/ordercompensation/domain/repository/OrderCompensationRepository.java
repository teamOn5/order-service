package com.teamon5.livepick.ordercompensation.domain.repository;

import com.teamon5.livepick.ordercompensation.domain.model.OrderCompensation;
import java.util.Optional;
import java.util.UUID;

public interface OrderCompensationRepository {

  OrderCompensation save(OrderCompensation compensation);

  Optional<OrderCompensation> findByCompensationUuid(UUID compensationUuid);
}
