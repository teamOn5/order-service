package com.teamon5.livepick.payment.domain.repository;

import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import java.util.Optional;
import java.util.UUID;

public interface PaymentTransactionRepository {

  PaymentTransaction save(PaymentTransaction transaction);

  Optional<PaymentTransaction> findByTransactionUuid(UUID transactionUuid);

  Optional<PaymentTransaction> findByCancelRequestUuid(UUID cancelRequestUuid);

  // 환불 거래가 가리킬 원 승인 거래다. 결제 하나에 성공한 승인은 하나뿐이다.
  Optional<PaymentTransaction> findSucceededApproval(Long paymentId);
}
