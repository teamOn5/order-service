package com.teamon5.livepick.order.application.service;

import java.time.LocalDateTime;
import java.util.UUID;

// payment 결과 이벤트를 주문에 반영하고 결과 이벤트를 Outbox에 남긴다. 호출한 쪽 트랜잭션에 참여한다.
// 없는 주문, 금액 불일치, 허용되지 않는 전이는 다시 처리해도 결과가 같으므로 로그만 남기고 건너뛴다.
// 다른 처리와 동시에 같은 주문을 바꾸면 낙관적 락 예외를 던지고, 호출한 쪽이 다시 처리한다.
public interface OrderPaymentService {

  // 승인 금액이 최종 결제 금액과 같을 때만 결제 완료로 바꾸고 OrderPaid를 남긴다.
  void approve(UUID orderUuid, UUID paymentUuid, long approvedAmount, LocalDateTime approvedAt);

  // 결제 전 주문을 취소하고 OrderCanceled(PAYMENT_FAILED)를 남긴다.
  void fail(UUID orderUuid, LocalDateTime failedAt);

  // 결제 대기 시간이 지나 결제 전 주문을 취소하고 OrderCanceled(PAYMENT_EXPIRED)를 남긴다.
  void expire(UUID orderUuid, LocalDateTime canceledAt);

  // 처리 중인 취소 요청을 확정하고 요청 사유로 OrderCanceled를 남긴다.
  void confirmCancel(UUID orderUuid, UUID cancelRequestUuid, long refundedAmount,
      LocalDateTime canceledAt);

  // 환불에 실패한 취소 요청을 되돌린다. 주문은 요청 전 상태로 돌아가고 이벤트는 남기지 않는다.
  void revertCancel(UUID orderUuid, UUID cancelRequestUuid);
}
