package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishService;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// 취소 요청·다른 배송 변경과 같은 주문을 동시에 바꾸면 낙관적 락으로 한쪽이 실패하므로 한 번 재시도한다.
@Service
public class OrderDeliveryServiceImpl implements OrderDeliveryService {

  private final OrderRepository orderRepository;
  private final OrderEventPublishService orderEventPublishService;
  private final TransactionTemplate transactionTemplate;

  public OrderDeliveryServiceImpl(OrderRepository orderRepository,
      OrderEventPublishService orderEventPublishService,
      PlatformTransactionManager transactionManager) {
    this.orderRepository = orderRepository;
    this.orderEventPublishService = orderEventPublishService;
    this.transactionTemplate = new TransactionTemplate(transactionManager);
  }

  @Override
  public OrderShop updateDelivery(UUID shopUuid, UUID orderShopUuid,
      DeliveryStatus deliveryStatus, String courierCompany, String trackingNumber) {
    String courier = strip(courierCompany);
    String tracking = strip(trackingNumber);
    return OptimisticLockRetry.retryOnce(() -> transactionTemplate.execute(status -> {
      Order order = SellerOrderLookup.findPaidShopOrder(orderRepository, shopUuid,
          orderShopUuid);
      LocalDateTime now = LocalDateTime.now();
      order.updateDelivery(orderShopUuid, deliveryStatus, courier, tracking, now);
      Order saved = orderRepository.save(order);
      OrderShop shop = findShop(saved, orderShopUuid);
      orderEventPublishService.publish(OrderEventPayloads.deliveryUpdated(saved, shop, now));
      return shop;
    }));
  }

  private static OrderShop findShop(Order order, UUID orderShopUuid) {
    return order.getShops().stream()
        .filter(shop -> shop.getOrderShopUuid().equals(orderShopUuid))
        .findFirst()
        .orElseThrow();
  }

  private static String strip(String value) {
    return value == null ? null : value.strip();
  }
}
