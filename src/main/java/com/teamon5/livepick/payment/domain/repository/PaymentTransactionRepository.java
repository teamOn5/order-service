package com.teamon5.livepick.payment.domain.repository;

import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentTransactionRepository {

  PaymentTransaction save(PaymentTransaction transaction);

  Optional<PaymentTransaction> findByTransactionUuid(UUID transactionUuid);

  Optional<PaymentTransaction> findByCancelRequestUuid(UUID cancelRequestUuid);

  // 환불 거래가 가리킬 원 승인 거래다. 결제 하나에 성공한 승인은 하나뿐이다.
  Optional<PaymentTransaction> findSucceededApproval(Long paymentId);

  // 결과를 모르거나 오래 처리 중인 거래 중 확인 횟수가 남았고 다음 확인 시각이 된 거래를
  // 오래된 순서로 가져온다. 승인 거래는 만들 때 5분 뒤를 다음 확인 시각으로 둔다.
  // 시각은 DB 시간대와 상관없이 앱 시계로만 비교한다.
  List<UUID> findReconcileTargetUuids(LocalDateTime now, int limit);
}
