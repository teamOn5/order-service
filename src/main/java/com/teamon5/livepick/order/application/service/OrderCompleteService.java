package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.domain.model.Order;
import java.time.LocalDateTime;
import java.util.UUID;

public interface OrderCompleteService {

  // 구매자가 본인 주문의 구매를 확정한다. 모든 쇼핑몰의 배송이 끝난 결제 완료 주문만 COMPLETED가 된다.
  // 이미 확정된 주문은 그대로 돌려주고 OrderCompleted를 다시 남기지 않는다.
  Order confirm(UUID accountUuid, UUID orderUuid);

  // 모든 쇼핑몰 묶음이 deliveredBefore 이전에 배송 완료된 결제 완료 주문을 시스템이 확정한다.
  // 주문마다 따로 트랜잭션을 열어 한 건이 실패해도 나머지는 확정한다. 확정한 건수를 돌려준다.
  int autoComplete(LocalDateTime deliveredBefore, int batchSize);
}
