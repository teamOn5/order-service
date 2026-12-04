package com.teamon5.livepick.order.domain.repository;

import com.msa.common.core.page.PageResult;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.Order;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository {

  Order save(Order order);

  Optional<Order> findByOrderUuid(UUID orderUuid);

  // status·기간이 null이면 조건을 걸지 않는다. 기간은 orderedFrom 이상 orderedTo 미만이다.
  PageResult<Order> findAllByAccount(UUID accountUuid, OrderStatus status,
      LocalDateTime orderedFrom, LocalDateTime orderedTo, int page, int size);
}
