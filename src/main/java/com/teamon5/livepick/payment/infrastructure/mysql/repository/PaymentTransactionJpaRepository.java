package com.teamon5.livepick.payment.infrastructure.mysql.repository;

import com.teamon5.livepick.payment.domain.enums.PaymentTransactionStatus;
import com.teamon5.livepick.payment.domain.enums.PaymentTransactionType;
import com.teamon5.livepick.payment.infrastructure.mysql.entity.PaymentTransactionEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentTransactionJpaRepository
    extends JpaRepository<PaymentTransactionEntity, Long> {

  Optional<PaymentTransactionEntity> findByTransactionUuid(UUID transactionUuid);

  Optional<PaymentTransactionEntity> findByCancelRequestUuid(UUID cancelRequestUuid);

  Optional<PaymentTransactionEntity> findFirstByPaymentIdAndTypeAndStatus(Long paymentId,
      PaymentTransactionType type, PaymentTransactionStatus status);
}
