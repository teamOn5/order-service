package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.application.dto.OrderCancelResult;
import java.util.UUID;

public interface OrderCancelService {

  // 구매자 본인 주문의 전체 취소를 요청한다. 주문은 CANCEL_REQUESTED가 되고 OrderCancelRequested를 남긴다.
  // 재고·쿠폰은 건드리지 않는다. 취소 확정은 payment 결과 이벤트를 받은 뒤에 한다.
  OrderCancelResult requestCancel(UUID accountUuid, UUID orderUuid, String reasonDetail);

  // 판매자가 자기 쇼핑몰 주문의 전체 취소를 요청한다. 쇼핑몰 관리자 권한은 호출하는 쪽이 먼저 확인한다.
  // 여러 쇼핑몰이 섞인 주문은 부분 취소가 되므로 4-1 결정 전까지 409로 막는다.
  OrderCancelResult requestSellerCancel(UUID shopUuid, UUID orderShopUuid, String reasonDetail);

  // 쿠폰 예약이 해제된 뒤 결제된 주문의 전체 취소를 시스템 사유로 요청한다. 호출한 쪽 트랜잭션에 참여한다.
  // 없는 주문, 이미 취소 중이거나 취소된 주문, 배송이 시작된 주문은 로그만 남기고 건너뛴다.
  void requestCouponReleasedCancel(UUID orderUuid);

  // 재고 예약이 만료돼 상품이 재고 확정을 거절한 주문의 전체 취소를 시스템 사유로 요청한다.
  // 건너뛰는 조건은 쿠폰 예약 해제 취소와 같다.
  void requestInventoryReleasedCancel(UUID orderUuid);

  // 탈퇴한 회원의 결제 전(CREATED) 주문마다 전체 취소를 시스템 사유로 요청한다. 호출한 쪽 트랜잭션에 참여한다.
  // 결제된 주문은 배송·구매 확정을 그대로 진행하므로 건드리지 않는다.
  void requestWithdrawnCancel(UUID accountUuid);
}
