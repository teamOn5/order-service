package com.teamon5.livepick.order.infrastructure.mysql.repository;

import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderShopEntity;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderShopJpaRepository extends JpaRepository<OrderShopEntity, Long> {

  List<OrderShopEntity> findAllByOrderIdInOrderByIdAsc(Collection<Long> orderIds);

  Optional<OrderShopEntity> findByOrderShopUuid(UUID orderShopUuid);

  // 주문 상태 조건이 있을 때만 orders를 확인하므로 정렬·기간은 idx_order_shops_shop_created를 탄다.
  @Query("SELECT s FROM OrderShopEntity s WHERE s.shopUuid = :shopUuid"
      + " AND s.deliveryStatus <> :excludedStatus"
      + " AND (:deliveryStatus IS NULL OR s.deliveryStatus = :deliveryStatus)"
      + " AND (:orderStatus IS NULL OR EXISTS (SELECT o.id FROM OrderEntity o"
      + " WHERE o.id = s.orderId AND o.status = :orderStatus))"
      + " AND (:orderedFrom IS NULL OR s.createdAt >= :orderedFrom)"
      + " AND (:orderedTo IS NULL OR s.createdAt < :orderedTo)")
  Page<OrderShopEntity> searchByShop(@Param("shopUuid") UUID shopUuid,
      @Param("excludedStatus") DeliveryStatus excludedStatus,
      @Param("orderStatus") OrderStatus orderStatus,
      @Param("deliveryStatus") DeliveryStatus deliveryStatus,
      @Param("orderedFrom") LocalDateTime orderedFrom,
      @Param("orderedTo") LocalDateTime orderedTo, Pageable pageable);
}
