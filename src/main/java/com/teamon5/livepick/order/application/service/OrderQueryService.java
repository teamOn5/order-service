package com.teamon5.livepick.order.application.service;

import com.msa.common.core.page.PageResult;
import com.teamon5.livepick.order.application.dto.OrderDetail;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.Order;
import java.time.LocalDate;
import java.util.UUID;

public interface OrderQueryService {

  // from·to는 주문일 기준이며 둘 다 포함한다. null이면 그쪽 기간 제한을 두지 않는다.
  PageResult<Order> getMyOrders(UUID accountUuid, OrderStatus status, LocalDate from,
      LocalDate to, int page, int size);

  OrderDetail getMyOrder(UUID accountUuid, UUID orderUuid);
}
