package com.teamon5.livepick.order.infrastructure.mysql.repository;

import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderEntity;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderJpaRepository extends JpaRepository<OrderEntity, Long> {

  Optional<OrderEntity> findByOrderUuid(UUID orderUuid);

  Optional<OrderEntity> findByAccountUuidAndIdempotencyKey(UUID accountUuid,
      String idempotencyKey);

  @Query("SELECT o FROM OrderEntity o WHERE o.accountUuid = :accountUuid"
      + " AND (:status IS NULL OR o.status = :status)"
      + " AND (:orderedFrom IS NULL OR o.orderedAt >= :orderedFrom)"
      + " AND (:orderedTo IS NULL OR o.orderedAt < :orderedTo)")
  Page<OrderEntity> searchByAccount(@Param("accountUuid") UUID accountUuid,
      @Param("status") OrderStatus status, @Param("orderedFrom") LocalDateTime orderedFrom,
      @Param("orderedTo") LocalDateTime orderedTo, Pageable pageable);

  // 쇼핑몰 묶음이 하나라도 배송 완료 전이거나 deliveredBefore 뒤에 배송 완료됐으면 제외한다.
  @Query("SELECT o.orderUuid FROM OrderEntity o WHERE o.status = :status"
      + " AND NOT EXISTS (SELECT s.id FROM OrderShopEntity s WHERE s.orderId = o.id"
      + " AND (s.deliveryStatus <> :delivered OR s.deliveredAt IS NULL"
      + " OR s.deliveredAt > :deliveredBefore))"
      + " ORDER BY o.id")
  List<UUID> findCompletableOrderUuids(@Param("status") OrderStatus status,
      @Param("delivered") DeliveryStatus delivered,
      @Param("deliveredBefore") LocalDateTime deliveredBefore, Pageable pageable);

  @Query("SELECT o.orderUuid FROM OrderEntity o WHERE o.accountUuid = :accountUuid"
      + " AND o.status = :status ORDER BY o.id")
  List<UUID> findOrderUuidsByAccountAndStatus(@Param("accountUuid") UUID accountUuid,
      @Param("status") OrderStatus status);

  // 조건에 맞으면 1, 다른 트랜잭션이 먼저 바꿨으면 0을 돌려준다.
  @Modifying(flushAutomatically = true)
  @Query("UPDATE OrderEntity o SET o.version = o.version + 1"
      + " WHERE o.id = :id AND o.version = :version")
  int incrementVersion(@Param("id") Long id, @Param("version") Long version);
}
