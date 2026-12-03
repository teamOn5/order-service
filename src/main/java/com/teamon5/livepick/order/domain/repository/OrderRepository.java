package com.teamon5.livepick.order.domain.repository;

import com.teamon5.livepick.order.domain.model.Order;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository {

  Order save(Order order);

  Optional<Order> findByOrderUuid(UUID orderUuid);
}
