package com.teamon5.livepick.order.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.ErrorCode;
import com.teamon5.livepick.order.domain.enums.CancelReason;
import com.teamon5.livepick.order.domain.enums.ReturnStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderReturn;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.domain.repository.OrderReturnRepository;
import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponInfo;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponQueryService;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderPaymentServiceImpl implements OrderPaymentService {

  // 다시 받아도 결과가 같은 거절이다. 이미 끝난 주문, 다른 취소 요청의 결과, 남은 결제액을 넘는 환불이다.
  private static final Set<ErrorCode> SKIPPED_ERRORS = Set.of(
      OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION, OrderErrorCode.CANCEL_REQUEST_MISMATCH,
      OrderErrorCode.INVALID_ORDER_AMOUNT);

  private final OrderRepository orderRepository;
  private final OrderReturnRepository orderReturnRepository;
  private final OrderCouponQueryService orderCouponQueryService;
  private final OrderEventPublishService orderEventPublishService;

  @Override
  @Transactional
  public void approve(UUID orderUuid, UUID paymentUuid, long approvedAmount,
      LocalDateTime approvedAt) {
    Optional<Order> found = findOrder(orderUuid, "PaymentApproved");
    if (found.isEmpty()) {
      return;
    }
    Order order = found.get();
    // 금액이 다르면 결제 완료로 두지 않는다. 환불 등 후속 조치는 운영자가 판단한다.
    if (order.getFinalPaymentAmount() != approvedAmount) {
      log.error("결제 승인 금액이 주문 결제 금액과 달라 반영하지 않습니다. orderUuid={}, paymentUuid={},"
              + " finalPaymentAmount={}, approvedAmount={}", orderUuid, paymentUuid,
          order.getFinalPaymentAmount(), approvedAmount);
      return;
    }
    if (!transition(order, () -> order.markPaid(approvedAt), "PaymentApproved")) {
      return;
    }
    Order saved = orderRepository.save(order);
    orderEventPublishService.publish(
        OrderEventPayloads.paid(saved, paymentUuid, coupons(saved)));
  }

  @Override
  @Transactional
  public void fail(UUID orderUuid, LocalDateTime failedAt) {
    Optional<Order> found = findOrder(orderUuid, "PaymentFailed");
    if (found.isEmpty()) {
      return;
    }
    Order order = found.get();
    if (!transition(order, () -> order.cancelUnpaid(failedAt), "PaymentFailed")) {
      return;
    }
    Order saved = orderRepository.save(order);
    orderEventPublishService.publish(OrderEventPayloads.paymentFailed(saved, coupons(saved)));
  }

  @Override
  @Transactional
  public void expire(UUID orderUuid, LocalDateTime canceledAt) {
    Optional<Order> found = findOrder(orderUuid, "PaymentCanceled(EXPIRED)");
    if (found.isEmpty()) {
      return;
    }
    Order order = found.get();
    if (!transition(order, () -> order.cancelUnpaid(canceledAt), "PaymentCanceled(EXPIRED)")) {
      return;
    }
    Order saved = orderRepository.save(order);
    orderEventPublishService.publish(OrderEventPayloads.paymentExpired(saved, coupons(saved)));
  }

  @Override
  @Transactional
  public void confirmCancel(UUID orderUuid, UUID cancelRequestUuid, long refundedAmount,
      LocalDateTime canceledAt) {
    Optional<Order> found = findOrder(orderUuid, "PaymentCanceled");
    if (found.isEmpty()) {
      return;
    }
    Order order = found.get();
    // 확정하면 요청 사유가 지워지므로 먼저 읽는다.
    CancelReason reason = cancelReason(order);
    boolean returnCancel = order.isReturnCancelRequested();
    if (!transition(order, () -> order.confirmCancel(cancelRequestUuid, refundedAmount,
        canceledAt), "PaymentCanceled")) {
      return;
    }
    Order saved = orderRepository.save(order);
    if (returnCancel) {
      approvedReturns(saved).forEach(orderReturn -> {
        orderReturn.complete(canceledAt);
        orderReturnRepository.save(orderReturn);
      });
    }
    orderEventPublishService.publish(OrderEventPayloads.cancelConfirmed(saved, coupons(saved),
        refundedAmount, reason, cancelRequestUuid));
  }

  @Override
  @Transactional
  public void revertCancel(UUID orderUuid, UUID cancelRequestUuid) {
    Optional<Order> found = findOrder(orderUuid, "PaymentCancelFailed");
    if (found.isEmpty()) {
      return;
    }
    Order order = found.get();
    boolean returnCancel = order.isReturnCancelRequested();
    if (!transition(order, () -> order.revertCancelRequest(cancelRequestUuid),
        "PaymentCancelFailed")) {
      return;
    }
    Order saved = orderRepository.save(order);
    // 환불이 실패한 반품은 신청 상태로 돌려 판매자가 다시 승인할 수 있게 한다.
    if (returnCancel) {
      approvedReturns(saved).forEach(orderReturn -> {
        orderReturn.revertApproval();
        orderReturnRepository.save(orderReturn);
      });
    }
  }

  private List<OrderReturn> approvedReturns(Order order) {
    return order.getShops().stream()
        .map(shop -> orderReturnRepository.findOpenByOrderShopUuid(shop.getOrderShopUuid()))
        .flatMap(Optional::stream)
        .filter(orderReturn -> orderReturn.getStatus() == ReturnStatus.APPROVED)
        .toList();
  }

  // 사유 컬럼을 추가하기 전에 요청된 취소는 사유가 없다. 구매자 요청으로 보고 남긴다.
  private static CancelReason cancelReason(Order order) {
    if (order.getCancelReason() != null) {
      return order.getCancelReason();
    }
    log.warn("취소 요청 사유가 없어 구매자 요청으로 확정합니다. orderUuid={}", order.getOrderUuid());
    return CancelReason.BUYER_REQUEST;
  }

  private Optional<Order> findOrder(UUID orderUuid, String eventType) {
    Optional<Order> order = orderRepository.findByOrderUuid(orderUuid);
    if (order.isEmpty()) {
      log.error("{} 대상 주문이 없어 건너뜁니다. orderUuid={}", eventType, orderUuid);
    }
    return order;
  }

  // 이미 취소된 주문의 승인처럼 다시 받아도 같은 거절은 로그만 남긴다.
  private static boolean transition(Order order, Runnable change, String eventType) {
    try {
      change.run();
      return true;
    } catch (BusinessException e) {
      if (!SKIPPED_ERRORS.contains(e.getErrorCode())) {
        throw e;
      }
      log.warn("{}를 현재 주문에 반영할 수 없어 건너뜁니다. orderUuid={}, status={}, error={}",
          eventType, order.getOrderUuid(), order.getStatus(), e.getErrorCode().code());
      return false;
    }
  }

  private List<OrderCouponInfo> coupons(Order order) {
    return orderCouponQueryService.getCoupons(order.getId());
  }
}
