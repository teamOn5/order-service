package com.teamon5.livepick.ordercompensation.infrastructure.mysql.repository;

import com.teamon5.livepick.ordercompensation.infrastructure.mysql.entity.OrderCompensationEntity;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderCompensationJpaRepository
    extends JpaRepository<OrderCompensationEntity, Long> {

  Optional<OrderCompensationEntity> findByCompensationUuid(UUID compensationUuid);

  @Query("SELECT c FROM OrderCompensationEntity c"
      + " WHERE c.status = :status AND c.nextRetryAt <= :now"
      + " ORDER BY c.nextRetryAt ASC, c.id ASC")
  List<OrderCompensationEntity> findDue(@Param("status") CompensationStatus status,
      @Param("now") LocalDateTime now, Pageable pageable);

  // 조건에 맞는 행만 바꾸므로 동시에 실행해도 한 트랜잭션만 1을 돌려받는다.
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("UPDATE OrderCompensationEntity c SET c.nextRetryAt = :leaseUntil"
      + " WHERE c.compensationUuid = :compensationUuid AND c.status = :status"
      + " AND c.nextRetryAt <= :now")
  int claim(@Param("compensationUuid") UUID compensationUuid,
      @Param("status") CompensationStatus status, @Param("now") LocalDateTime now,
      @Param("leaseUntil") LocalDateTime leaseUntil);
}
