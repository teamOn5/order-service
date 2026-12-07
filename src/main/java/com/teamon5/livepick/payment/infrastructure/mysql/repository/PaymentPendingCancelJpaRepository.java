package com.teamon5.livepick.payment.infrastructure.mysql.repository;

import com.teamon5.livepick.payment.domain.enums.PaymentPendingCancelStatus;
import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.infrastructure.mysql.entity.PaymentPendingCancelEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentPendingCancelJpaRepository
    extends JpaRepository<PaymentPendingCancelEntity, Long> {

  boolean existsByCancelRequestUuid(UUID cancelRequestUuid);

  @Query("SELECT c.id FROM PaymentPendingCancelEntity c"
      + " JOIN PaymentEntity p ON p.id = c.paymentId"
      + " WHERE c.status = :status AND p.status <> :processing ORDER BY c.id")
  List<Long> findWaitingIds(@Param("status") PaymentPendingCancelStatus status,
      @Param("processing") PaymentStatus processing, Pageable pageable);
}
