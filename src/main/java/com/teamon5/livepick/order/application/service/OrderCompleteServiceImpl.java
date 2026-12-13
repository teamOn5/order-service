package com.teamon5.livepick.order.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishService;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// 판매자 배송 처리나 결제 이벤트와 같은 주문을 동시에 바꾸면 낙관적 락으로 한쪽이 실패하므로 한 번 재시도한다.
@Slf4j
@Service
public class OrderCompleteServiceImpl implements OrderCompleteService {

  private final OrderRepository orderRepository;
  private final OrderEventPublishService orderEventPublishService;
  private final TransactionTemplate transactionTemplate;

  public OrderCompleteServiceImpl(OrderRepository orderRepository,
      OrderEventPublishService orderEventPublishService,
      PlatformTransactionManager transactionManager) {
    this.orderRepository = orderRepository;
    this.orderEventPublishService = orderEventPublishService;
    this.transactionTemplate = new TransactionTemplate(transactionManager);
  }

  @Override
  public Order confirm(UUID accountUuid, UUID orderUuid) {
    requireAccount(accountUuid);
    return OptimisticLockRetry.retryOnce(() -> confirmOnce(accountUuid, orderUuid));
  }

  @Override
  public int autoComplete(LocalDateTime deliveredBefore, int batchSize) {
    int completed = 0;
    for (UUID orderUuid : orderRepository.findAutoCompletableOrderUuids(deliveredBefore,
        batchSize)) {
      try {
        if (OptimisticLockRetry.retryOnce(() -> autoCompleteOnce(orderUuid))) {
          completed++;
        }
      } catch (RuntimeException e) {
        log.error("자동 구매 확정에 실패해 다음 주기에 다시 시도합니다. orderUuid={}", orderUuid, e);
      }
    }
    return completed;
  }

  // 조회 뒤 구매자가 먼저 확정했거나 반품을 신청하는 등 상태가 바뀐 주문은 건너뛴다.
  private boolean autoCompleteOnce(UUID orderUuid) {
    return Boolean.TRUE.equals(transactionTemplate.execute(status -> {
      Order order = orderRepository.findByOrderUuid(orderUuid).orElse(null);
      if (order == null || order.getStatus() != OrderStatus.PAID || !allDelivered(order)) {
        return false;
      }
      order.complete(now());
      Order saved = orderRepository.save(order);
      orderEventPublishService.publish(
          OrderEventPayloads.completed(saved, OrderEventPayloads.SYSTEM));
      return true;
    }));
  }

  private Order confirmOnce(UUID accountUuid, UUID orderUuid) {
    return transactionTemplate.execute(status -> {
      Order order = findOwnedOrder(accountUuid, orderUuid);
      // 버튼을 두 번 누르거나 재시도해도 같은 결과를 돌려주고 이벤트는 한 번만 남긴다.
      if (order.isCompleted()) {
        return order;
      }
      order.complete(now());
      Order saved = orderRepository.save(order);
      orderEventPublishService.publish(
          OrderEventPayloads.completed(saved, OrderEventPayloads.BUYER));
      return saved;
    });
  }

  // 다른 사람 주문의 존재 여부를 드러내지 않도록 소유자가 아니어도 404로 응답한다.
  private Order findOwnedOrder(UUID accountUuid, UUID orderUuid) {
    return orderRepository.findByOrderUuid(orderUuid)
        .filter(order -> order.getAccountUuid().equals(accountUuid))
        .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
  }

  // DB(DATETIME(6))에 저장되는 값과 첫 응답·이벤트의 확정 시각이 같도록 마이크로초로 자른다.
  private static LocalDateTime now() {
    return LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
  }

  private static boolean allDelivered(Order order) {
    return order.getShops().stream()
        .allMatch(shop -> shop.getDeliveryStatus() == DeliveryStatus.DELIVERED);
  }

  private static void requireAccount(UUID accountUuid) {
    if (accountUuid == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
  }
}
