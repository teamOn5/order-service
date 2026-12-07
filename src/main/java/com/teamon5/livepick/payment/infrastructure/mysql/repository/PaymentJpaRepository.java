package com.teamon5.livepick.payment.infrastructure.mysql.repository;

import com.teamon5.livepick.payment.infrastructure.mysql.entity.PaymentEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentJpaRepository extends JpaRepository<PaymentEntity, Long> {

  Optional<PaymentEntity> findByPaymentUuid(UUID paymentUuid);

  Optional<PaymentEntity> findByOrderUuid(UUID orderUuid);
}
