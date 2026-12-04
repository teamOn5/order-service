package com.teamon5.livepick.orderevent.infrastructure.mysql.repository;

import com.teamon5.livepick.orderevent.domain.enums.OutboxStatus;
import com.teamon5.livepick.orderevent.infrastructure.mysql.entity.OutboxEventEntity;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxEventJpaRepository extends JpaRepository<OutboxEventEntity, Long> {

  Optional<OutboxEventEntity> findByEventId(UUID eventId);

  // 같은 주문에 먼저 저장된 미발행 건이 있으면 뒤 건은 고르지 않아 주문 단위 발행 순서를 지킨다.
  @Query("SELECT e FROM OutboxEventEntity e"
      + " WHERE e.status = :status AND e.nextRetryAt <= :now"
      + " AND NOT EXISTS (SELECT p.id FROM OutboxEventEntity p"
      + " WHERE p.aggregateUuid = e.aggregateUuid AND p.status = :status AND p.id < e.id)"
      + " ORDER BY e.id ASC")
  List<OutboxEventEntity> findDue(@Param("status") OutboxStatus status,
      @Param("now") LocalDateTime now, Pageable pageable);

  // 조건에 맞는 행만 바꾸므로 동시에 실행해도 한 트랜잭션만 1을 돌려받는다.
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("UPDATE OutboxEventEntity e SET e.nextRetryAt = :leaseUntil"
      + " WHERE e.eventId = :eventId AND e.status = :status AND e.nextRetryAt <= :now")
  int claim(@Param("eventId") UUID eventId, @Param("status") OutboxStatus status,
      @Param("now") LocalDateTime now, @Param("leaseUntil") LocalDateTime leaseUntil);
}
