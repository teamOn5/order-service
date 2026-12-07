package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.application.dto.OrderCancelResult;
import java.util.UUID;

public interface OrderCancelService {

  // 구매자 본인 주문의 전체 취소를 요청한다. 주문은 CANCEL_REQUESTED가 되고 OrderCancelRequested를 남긴다.
  // 재고·쿠폰은 건드리지 않는다. 취소 확정은 payment 결과 이벤트를 받은 뒤에 한다.
  OrderCancelResult requestCancel(UUID accountUuid, UUID orderUuid, String reasonDetail);
}
