package com.teamon5.livepick.payment.domain.repository;

import com.teamon5.livepick.payment.domain.model.PaymentPendingCancel;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentPendingCancelRepository {

  // 다른 인스턴스가 먼저 처리한 요청을 저장하면 OptimisticLockingFailureException이 난다.
  PaymentPendingCancel save(PaymentPendingCancel pendingCancel);

  Optional<PaymentPendingCancel> findById(Long id);

  boolean existsByCancelRequestUuid(UUID cancelRequestUuid);

  // 승인이 끝난(PROCESSING이 아닌) 결제의 대기 요청을 먼저 받은 순서로 가져온다.
  List<Long> findWaitingIdsOfSettledPayments(int limit);
}
