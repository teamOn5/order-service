package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.application.dto.OrderReturnCommand;
import com.teamon5.livepick.order.domain.model.OrderReturn;
import java.util.UUID;

public interface OrderReturnService {

  // 본인 주문의 쇼핑몰 묶음 반품을 신청한다. 주문은 PAID로 두고 쇼핑몰 묶음 배송이 RETURN_REQUESTED가 된다.
  OrderReturn requestReturn(UUID accountUuid, UUID orderUuid, OrderReturnCommand command);

  OrderReturn getReturn(UUID accountUuid, UUID orderUuid, UUID returnUuid);

  // 판매자가 반품을 승인하면 결제액 전부의 환불을 OrderCancelRequested로 요청한다.
  // 쇼핑몰 관리자 권한은 호출하는 쪽이 먼저 확인한다. 반품 완료는 payment 결과 이벤트 뒤에 반영한다.
  OrderReturn approveReturn(UUID shopUuid, UUID orderShopUuid);

  // 거절하면 쇼핑몰 묶음 배송이 DELIVERED로 돌아간다.
  OrderReturn rejectReturn(UUID shopUuid, UUID orderShopUuid, String rejectReason);
}
