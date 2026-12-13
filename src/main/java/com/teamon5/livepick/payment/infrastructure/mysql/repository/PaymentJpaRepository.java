package com.teamon5.livepick.payment.infrastructure.mysql.repository;

import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.infrastructure.mysql.entity.PaymentEntity;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentJpaRepository extends JpaRepository<PaymentEntity, Long> {

  Optional<PaymentEntity> findByPaymentUuid(UUID paymentUuid);

  Optional<PaymentEntity> findByOrderUuid(UUID orderUuid);

  @Query("SELECT p.paymentUuid FROM PaymentEntity p"
      + " WHERE p.status = :status AND p.expiresAt <= :now ORDER BY p.expiresAt, p.id")
  List<UUID> findPaymentUuidsExpiredAt(@Param("status") PaymentStatus status,
      @Param("now") LocalDateTime now, Pageable pageable);
}
