package com.teamon5.livepick.payment.domain.repository;

import com.teamon5.livepick.payment.domain.model.Payment;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository {

  // 다른 트랜잭션이 먼저 바꾼 결제를 저장하면 OptimisticLockingFailureException이 난다.
  Payment save(Payment payment);

  Optional<Payment> findByPaymentUuid(UUID paymentUuid);

  Optional<Payment> findByOrderUuid(UUID orderUuid);

  Optional<Payment> findById(Long id);

  // 만료 시각이 지난 READY 결제를 오래된 순서로 가져온다. 상태는 처리할 때 다시 확인한다.
  List<UUID> findExpiredReadyPaymentUuids(LocalDateTime now, int limit);
}
