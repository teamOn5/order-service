package com.teamon5.livepick.order.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.dto.OrderCancelResult;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.orderevent.application.dto.OrderCancelRequestedEvent;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishService;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Supplier;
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
    String detail = blankToNull(reasonDetail);
    return retryOnce(() -> requestOnce(() -> findOwnedOrder(accountUuid, orderUuid),
        (order, now) -> OrderEventPayloads.buyerCancelRequested(order, detail, now)));
  }

  @Override
  public OrderCancelResult requestSellerCancel(UUID shopUuid, UUID orderShopUuid,
      String reasonDetail) {
    String detail = blankToNull(reasonDetail);
    return retryOnce(() -> requestOnce(() -> findSingleShopOrder(shopUuid, orderShopUuid),
        (order, now) -> OrderEventPayloads.sellerCancelRequested(order, detail, now)));
  }

  private OrderCancelResult retryOnce(Supplier<OrderCancelResult> request) {
    try {
      return request.get();
    } catch (OptimisticLockingFailureException first) {
      try {
        return request.get();
      } catch (OptimisticLockingFailureException again) {
        throw new BusinessException(OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION, again);
      }
    }
  }

  private OrderCancelResult requestOnce(Supplier<Order> orderLoader,
      BiFunction<Order, LocalDateTime, OrderCancelRequestedEvent> eventFactory) {
    return transactionTemplate.execute(status -> {
      Order order = orderLoader.get();
      LocalDateTime now = LocalDateTime.now();
      order.requestCancel(UUID.randomUUID());
      Order saved = orderRepository.save(order);
      orderEventPublishService.publish(eventFactory.apply(saved, now));
      return new OrderCancelResult(saved, saved.remainingPaidAmount());
    });
  }

  // 판매자 조회와 같이 다른 쇼핑몰의 주문이거나 결제 전 주문이면 없는 주문으로 응답한다.
  private Order findSingleShopOrder(UUID shopUuid, UUID orderShopUuid) {
    Order order = orderRepository.findByShopAndOrderShopUuid(shopUuid, orderShopUuid)
        .filter(found -> found.shop().getDeliveryStatus() != DeliveryStatus.BEFORE_PAYMENT)
        .flatMap(found -> orderRepository.findByOrderUuid(found.orderUuid()))
        .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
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
