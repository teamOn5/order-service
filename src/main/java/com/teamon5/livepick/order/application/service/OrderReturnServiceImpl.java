package com.teamon5.livepick.order.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.dto.OrderReturnCommand;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderReturn;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.domain.repository.OrderReturnRepository;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

// 주문 상태와 반품 신청을 한 트랜잭션에 저장한다. 같은 주문을 동시에 바꾸면 낙관적 락으로 한쪽이 실패하므로 한 번 재시도한다.
@Service
public class OrderReturnServiceImpl implements OrderReturnService {

  private final OrderRepository orderRepository;
  private final OrderReturnRepository orderReturnRepository;
  private final OrderEventPublishService orderEventPublishService;
  private final TransactionTemplate transactionTemplate;

  public OrderReturnServiceImpl(OrderRepository orderRepository,
      OrderReturnRepository orderReturnRepository,
      OrderEventPublishService orderEventPublishService,
      PlatformTransactionManager transactionManager) {
    this.orderRepository = orderRepository;
    this.orderReturnRepository = orderReturnRepository;
    this.orderEventPublishService = orderEventPublishService;
    this.transactionTemplate = new TransactionTemplate(transactionManager);
  }

  @Override
  public OrderReturn requestReturn(UUID accountUuid, UUID orderUuid,
      OrderReturnCommand command) {
    requireAccount(accountUuid);
    return OptimisticLockRetry.retryOnce(() -> transactionTemplate.execute(status -> {
      Order order = findOwnedOrder(accountUuid, orderUuid);
      OrderShop shop = order.requestReturn(command.orderShopUuid());
      orderRepository.save(order);
      return orderReturnRepository.save(OrderReturn.create(order, shop, command.reason(),
          command.reasonDetail(), command.pickupMethod(), command.driverMessage(),
          LocalDateTime.now()));
    }));
  }

  @Override
  @Transactional(readOnly = true)
  public OrderReturn getReturn(UUID accountUuid, UUID orderUuid, UUID returnUuid) {
    requireAccount(accountUuid);
    return orderReturnRepository.findByReturnUuid(returnUuid)
        .filter(found -> found.getAccountUuid().equals(accountUuid)
            && found.getOrderUuid().equals(orderUuid))
        .orElseThrow(() -> new BusinessException(OrderErrorCode.RETURN_NOT_FOUND));
  }

  @Override
  @Transactional(readOnly = true)
  public List<OrderReturn> getReturns(UUID accountUuid, UUID orderUuid) {
    requireAccount(accountUuid);
    Order order = findOwnedOrder(accountUuid, orderUuid);
    return orderReturnRepository.findAllByOrderShopUuids(order.getShops().stream()
        .map(OrderShop::getOrderShopUuid)
        .toList());
  }

  // 다른 쇼핑몰의 묶음이면 존재 여부를 드러내지 않도록 신청이 없는 것과 같이 응답한다.
  @Override
  @Transactional(readOnly = true)
  public OrderReturn getSellerReturn(UUID shopUuid, UUID orderShopUuid) {
    return orderReturnRepository.findLatestByOrderShopUuid(orderShopUuid)
        .filter(found -> found.getShopUuid().equals(shopUuid))
        .orElseThrow(() -> new BusinessException(OrderErrorCode.RETURN_NOT_FOUND));
  }

  @Override
  public OrderReturn approveReturn(UUID shopUuid, UUID orderShopUuid) {
    return OptimisticLockRetry.retryOnce(() -> transactionTemplate.execute(status -> {
      Order order = SellerOrderLookup.findPaidShopOrder(orderRepository, shopUuid, orderShopUuid);
      OrderReturn orderReturn = findOpenReturn(orderShopUuid);
      LocalDateTime now = LocalDateTime.now();
      order.approveReturn(orderShopUuid, UUID.randomUUID());
      orderReturn.approve(now);
      Order saved = orderRepository.save(order);
      orderEventPublishService.publish(OrderEventPayloads.returnApprovedCancelRequested(saved,
          now));
      return orderReturnRepository.save(orderReturn);
    }));
  }

  @Override
  public OrderReturn rejectReturn(UUID shopUuid, UUID orderShopUuid, String rejectReason) {
    return OptimisticLockRetry.retryOnce(() -> transactionTemplate.execute(status -> {
      Order order = SellerOrderLookup.findPaidShopOrder(orderRepository, shopUuid, orderShopUuid);
      OrderReturn orderReturn = findOpenReturn(orderShopUuid);
      orderReturn.reject(rejectReason, LocalDateTime.now());
      order.rejectReturn(orderShopUuid);
      orderRepository.save(order);
      return orderReturnRepository.save(orderReturn);
    }));
  }

  private OrderReturn findOpenReturn(UUID orderShopUuid) {
    return orderReturnRepository.findOpenByOrderShopUuid(orderShopUuid)
        .orElseThrow(() -> new BusinessException(OrderErrorCode.RETURN_NOT_FOUND));
  }

  // 다른 사람 주문의 존재 여부를 드러내지 않도록 소유자가 아니어도 404로 응답한다.
  private Order findOwnedOrder(UUID accountUuid, UUID orderUuid) {
    return orderRepository.findByOrderUuid(orderUuid)
        .filter(order -> order.getAccountUuid().equals(accountUuid))
        .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
  }

  private static void requireAccount(UUID accountUuid) {
    if (accountUuid == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
  }
}
