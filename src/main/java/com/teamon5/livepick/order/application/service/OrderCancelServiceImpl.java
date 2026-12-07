package com.teamon5.livepick.order.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.dto.OrderCancelResult;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishService;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// 결제 승인 이벤트 처리와 같은 주문을 동시에 바꾸면 낙관적 락으로 한쪽이 실패한다.
// 사용자 요청이 그 때문에 실패하지 않도록 주문을 다시 읽어 한 번 더 처리하고, 그래도 충돌하면 409로 응답한다.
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
    try {
      return requestOnce(accountUuid, orderUuid, reasonDetail);
    } catch (OptimisticLockingFailureException first) {
      try {
        return requestOnce(accountUuid, orderUuid, reasonDetail);
      } catch (OptimisticLockingFailureException again) {
        throw new BusinessException(OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION, again);
      }
    }
  }

  private OrderCancelResult requestOnce(UUID accountUuid, UUID orderUuid, String reasonDetail) {
    return transactionTemplate.execute(status -> {
      Order order = findOwnedOrder(accountUuid, orderUuid);
      LocalDateTime now = LocalDateTime.now();
      order.requestCancel(UUID.randomUUID());
      Order saved = orderRepository.save(order);
      orderEventPublishService.publish(
          OrderEventPayloads.buyerCancelRequested(saved, blankToNull(reasonDetail), now));
      return new OrderCancelResult(saved, saved.remainingPaidAmount());
    });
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
