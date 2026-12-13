package com.teamon5.livepick.order.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.event.order.OrderCancelRequestedEvent;
import com.teamon5.livepick.order.application.dto.OrderCancelResult;
import com.teamon5.livepick.order.domain.enums.CancelReason;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishService;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

// 결제 승인 이벤트 처리와 같은 주문을 동시에 바꾸면 낙관적 락으로 한쪽이 실패하므로 한 번 재시도한다.
@Slf4j
@Service
public class OrderCancelServiceImpl implements OrderCancelService {

  private final OrderRepository orderRepository;
  private final OrderEventPublishService orderEventPublishService;
  private final TransactionTemplate transactionTemplate;

  public OrderCancelServiceImpl(OrderRepository orderRepository,
      OrderEventPublishService orderEventPublishService,
      PlatformTransactionManager transactionManager) {
    this.orderRepository = orderRepository;
    this.orderEventPublishService = orderEventPublishService;
    this.transactionTemplate = new TransactionTemplate(transactionManager);
  }

  @Override
  public OrderCancelResult requestCancel(UUID accountUuid, UUID orderUuid, String reasonDetail) {
    requireAccount(accountUuid);
    String detail = blankToNull(reasonDetail);
    return OptimisticLockRetry.retryOnce(() -> requestOnce(
        () -> findOwnedOrder(accountUuid, orderUuid), CancelReason.BUYER_REQUEST,
        (order, now) -> OrderEventPayloads.buyerCancelRequested(order, detail, now)));
  }

  @Override
  public OrderCancelResult requestSellerCancel(UUID shopUuid, UUID orderShopUuid,
      String reasonDetail) {
    String detail = blankToNull(reasonDetail);
    return OptimisticLockRetry.retryOnce(() -> requestOnce(
        () -> findSingleShopOrder(shopUuid, orderShopUuid), CancelReason.SELLER_REQUEST,
        (order, now) -> OrderEventPayloads.sellerCancelRequested(order, detail, now)));
  }

  // Kafka Consumer에서 호출되므로 낙관적 락 충돌은 여기서 재시도하지 않고 메시지 재처리에 맡긴다.
  @Override
  @Transactional
  public void requestCouponReleasedCancel(UUID orderUuid) {
    requestSystemCancel(orderUuid, CancelReason.COUPON_RESERVATION_RELEASED,
        OrderEventPayloads::couponReleasedCancelRequested);
  }

  @Override
  @Transactional
  public void requestInventoryReleasedCancel(UUID orderUuid) {
    requestSystemCancel(orderUuid, CancelReason.INVENTORY_RESERVATION_RELEASED,
        OrderEventPayloads::inventoryReleasedCancelRequested);
  }

  private void requestSystemCancel(UUID orderUuid, CancelReason reason,
      BiFunction<Order, LocalDateTime, OrderCancelRequestedEvent> eventFactory) {
    Optional<Order> found = orderRepository.findByOrderUuid(orderUuid);
    if (found.isEmpty()) {
      log.error("시스템 취소 대상 주문이 없어 건너뜁니다. orderUuid={}", orderUuid);
      return;
    }
    Order order = found.get();
    if (order.getStatus() == OrderStatus.CANCEL_REQUESTED
        || order.getStatus() == OrderStatus.CANCELED) {
      log.info("이미 취소 중이거나 취소된 주문이라 건너뜁니다. orderUuid={}, status={}", orderUuid,
          order.getStatus());
      return;
    }
    try {
      order.requestCancel(UUID.randomUUID(), reason);
    } catch (BusinessException e) {
      log.error("예약이 해제된 주문을 취소할 수 없어 건너뜁니다. 환불은 운영자가 처리해야 합니다."
              + " orderUuid={}, status={}, error={}", orderUuid, order.getStatus(),
          e.getErrorCode().code());
      return;
    }
    Order saved = orderRepository.save(order);
    orderEventPublishService.publish(
        eventFactory.apply(saved, LocalDateTime.now()));
  }

  @Override
  @Transactional
  public void requestWithdrawnCancel(UUID accountUuid) {
    List<UUID> orderUuids =
        orderRepository.findOrderUuidsByAccountAndStatus(accountUuid, OrderStatus.CREATED);
    for (UUID orderUuid : orderUuids) {
      Order order = orderRepository.findByOrderUuid(orderUuid).orElseThrow();
      // 목록 조회 뒤 결제가 먼저 반영된 주문은 결제된 주문 정책대로 그대로 둔다.
      if (order.getStatus() != OrderStatus.CREATED) {
        log.info("탈퇴 회원 주문이 결제 전 상태가 아니라 건너뜁니다. orderUuid={}, status={}",
            orderUuid, order.getStatus());
        continue;
      }
      order.requestCancel(UUID.randomUUID(), CancelReason.USER_WITHDRAWN);
      Order saved = orderRepository.save(order);
      orderEventPublishService.publish(
          OrderEventPayloads.withdrawnCancelRequested(saved, LocalDateTime.now()));
    }
    log.info("탈퇴 회원의 결제 전 주문을 취소 요청했습니다. accountUuid={}, count={}", accountUuid,
        orderUuids.size());
  }

  private OrderCancelResult requestOnce(Supplier<Order> orderLoader, CancelReason reason,
      BiFunction<Order, LocalDateTime, OrderCancelRequestedEvent> eventFactory) {
    return transactionTemplate.execute(status -> {
      Order order = orderLoader.get();
      LocalDateTime now = LocalDateTime.now();
      order.requestCancel(UUID.randomUUID(), reason);
      Order saved = orderRepository.save(order);
      orderEventPublishService.publish(eventFactory.apply(saved, now));
      return new OrderCancelResult(saved, saved.remainingPaidAmount());
    });
  }

  private Order findSingleShopOrder(UUID shopUuid, UUID orderShopUuid) {
    Order order = SellerOrderLookup.findPaidShopOrder(orderRepository, shopUuid, orderShopUuid);
    if (order.getShops().size() > 1) {
      throw new BusinessException(OrderErrorCode.MULTI_SHOP_ORDER_CANCEL_NOT_SUPPORTED);
    }
    return order;
  }

  // 다른 사람 주문의 존재 여부를 드러내지 않도록 소유자가 아니어도 404로 응답한다.
  private Order findOwnedOrder(UUID accountUuid, UUID orderUuid) {
    return orderRepository.findByOrderUuid(orderUuid)
        .filter(order -> order.getAccountUuid().equals(accountUuid))
        .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  private static void requireAccount(UUID accountUuid) {
    if (accountUuid == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
  }
}
