package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.application.dto.OrderReturnCommand;
import com.teamon5.livepick.order.domain.model.OrderReturn;
import java.util.UUID;

public interface OrderReturnService {

  // 본인 주문의 쇼핑몰 묶음 반품을 신청한다. 주문은 PAID로 두고 쇼핑몰 묶음 배송이 RETURN_REQUESTED가 된다.
  OrderReturn requestReturn(UUID accountUuid, UUID orderUuid, OrderReturnCommand command);

  OrderReturn getReturn(UUID accountUuid, UUID orderUuid, UUID returnUuid);
}
