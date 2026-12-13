package com.teamon5.livepick.order.domain.repository;

import com.msa.common.core.page.PageResult;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.SellerOrder;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository {

  Order save(Order order);

  Optional<Order> findByOrderUuid(UUID orderUuid);

  Optional<Order> findByAccountAndIdempotencyKey(UUID accountUuid, String idempotencyKey);

  // status·기간이 null이면 조건을 걸지 않는다. 기간은 orderedFrom 이상 orderedTo 미만이다.
  PageResult<Order> findAllByAccount(UUID accountUuid, OrderStatus status,
      LocalDateTime orderedFrom, LocalDateTime orderedTo, int page, int size);

  // 결제 전(BEFORE_PAYMENT) 쇼핑몰 주문은 제외한다. 조건과 기간 규칙은 findAllByAccount와 같다.
  PageResult<SellerOrder> findAllByShopAfterPayment(UUID shopUuid, OrderStatus orderStatus,
      DeliveryStatus deliveryStatus, LocalDateTime orderedFrom, LocalDateTime orderedTo,
      int page, int size);

  Optional<SellerOrder> findByShopAndOrderShopUuid(UUID shopUuid, UUID orderShopUuid);

  // 결제 완료 주문 중 모든 쇼핑몰 묶음이 deliveredBefore 이전에 배송 완료된 주문을 오래된 순으로 고른다.
  List<UUID> findAutoCompletableOrderUuids(LocalDateTime deliveredBefore, int limit);

  List<UUID> findOrderUuidsByAccountAndStatus(UUID accountUuid, OrderStatus status);
}
