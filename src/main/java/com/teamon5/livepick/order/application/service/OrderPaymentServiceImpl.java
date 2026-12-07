package com.teamon5.livepick.order.application.service;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponInfo;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponQueryService;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderPaymentServiceImpl implements OrderPaymentService {

  private final OrderRepository orderRepository;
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

  private Optional<Order> findOrder(UUID orderUuid, String eventType) {
    Optional<Order> order = orderRepository.findByOrderUuid(orderUuid);
    if (order.isEmpty()) {
      log.error("{} 대상 주문이 없어 건너뜁니다. orderUuid={}", eventType, orderUuid);
    }
    return order;
  }

  // 이미 취소된 주문의 승인처럼 허용되지 않는 전이는 다시 받아도 같으므로 로그만 남긴다.
  private static boolean transition(Order order, Runnable change, String eventType) {
    try {
      change.run();
      return true;
    } catch (BusinessException e) {
      if (e.getErrorCode() != OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION) {
        throw e;
      }
      log.warn("{}를 현재 주문 상태에 반영할 수 없어 건너뜁니다. orderUuid={}, status={}", eventType,
          order.getOrderUuid(), order.getStatus());
      return false;
    }
  }

  private List<OrderCouponInfo> coupons(Order order) {
    return orderCouponQueryService.getCoupons(order.getId());
  }
}
