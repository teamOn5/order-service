package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.domain.model.Order;
import java.util.UUID;

public interface OrderCompleteService {

  // 구매자가 본인 주문의 구매를 확정한다. 모든 쇼핑몰의 배송이 끝난 결제 완료 주문만 COMPLETED가 된다.
  // 이미 확정된 주문은 그대로 돌려주고 OrderCompleted를 다시 남기지 않는다.
  Order confirm(UUID accountUuid, UUID orderUuid);
}
