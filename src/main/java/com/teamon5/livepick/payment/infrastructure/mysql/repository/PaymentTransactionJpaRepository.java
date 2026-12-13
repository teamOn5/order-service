package com.teamon5.livepick.payment.infrastructure.mysql.repository;

import com.teamon5.livepick.payment.domain.enums.PaymentTransactionStatus;
import com.teamon5.livepick.payment.domain.enums.PaymentTransactionType;
import com.teamon5.livepick.payment.infrastructure.mysql.entity.PaymentTransactionEntity;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentTransactionJpaRepository
    extends JpaRepository<PaymentTransactionEntity, Long> {

  Optional<PaymentTransactionEntity> findByTransactionUuid(UUID transactionUuid);

  Optional<PaymentTransactionEntity> findByCancelRequestUuid(UUID cancelRequestUuid);

  Optional<PaymentTransactionEntity> findFirstByPaymentIdAndTypeAndStatus(Long paymentId,
      PaymentTransactionType type, PaymentTransactionStatus status);

  @Query("SELECT t.transactionUuid FROM PaymentTransactionEntity t"
      + " WHERE t.reconcileCount < :maxCount"
      + " AND (t.nextReconcileAt IS NULL OR t.nextReconcileAt <= :now)"
      + " AND t.status IN :statuses ORDER BY t.id")
  List<UUID> findReconcileTargets(@Param("maxCount") int maxCount,
      @Param("now") LocalDateTime now,
      @Param("statuses") List<PaymentTransactionStatus> statuses, Pageable pageable);
}
