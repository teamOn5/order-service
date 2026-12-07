package com.teamon5.livepick.payment.domain.repository;

import com.teamon5.livepick.payment.domain.model.Payment;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository {

  // 다른 트랜잭션이 먼저 바꾼 결제를 저장하면 OptimisticLockingFailureException이 난다.
  Payment save(Payment payment);

  Optional<Payment> findByPaymentUuid(UUID paymentUuid);

  Optional<Payment> findByOrderUuid(UUID orderUuid);
}
