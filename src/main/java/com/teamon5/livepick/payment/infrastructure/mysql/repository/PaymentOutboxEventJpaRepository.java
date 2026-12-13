package com.teamon5.livepick.payment.infrastructure.mysql.repository;

import com.teamon5.livepick.payment.domain.enums.PaymentOutboxStatus;
import com.teamon5.livepick.payment.infrastructure.mysql.entity.PaymentOutboxEventEntity;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentOutboxEventJpaRepository
    extends JpaRepository<PaymentOutboxEventEntity, Long> {

  Optional<PaymentOutboxEventEntity> findByEventId(UUID eventId);

  // 같은 결제에 먼저 저장된 미발행 건이 있으면 뒤 건은 고르지 않아 결제 단위 발행 순서를 지킨다.
  @Query("SELECT e FROM PaymentOutboxEventEntity e"
      + " WHERE e.status = :status AND e.nextRetryAt <= :now"
      + " AND NOT EXISTS (SELECT p.id FROM PaymentOutboxEventEntity p"
      + " WHERE p.aggregateUuid = e.aggregateUuid AND p.status = :status AND p.id < e.id)"
      + " ORDER BY e.id ASC")
  List<PaymentOutboxEventEntity> findDue(@Param("status") PaymentOutboxStatus status,
      @Param("now") LocalDateTime now, Pageable pageable);

  // 조건에 맞는 행만 바꾸므로 동시에 실행해도 한 트랜잭션만 1을 돌려받는다.
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("UPDATE PaymentOutboxEventEntity e SET e.nextRetryAt = :leaseUntil"
      + " WHERE e.eventId = :eventId AND e.status = :status AND e.nextRetryAt <= :now")
  int claim(@Param("eventId") UUID eventId, @Param("status") PaymentOutboxStatus status,
      @Param("now") LocalDateTime now, @Param("leaseUntil") LocalDateTime leaseUntil);
}
