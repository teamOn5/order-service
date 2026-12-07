package com.teamon5.livepick.payment.domain.repository;

import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import java.util.Optional;
import java.util.UUID;

public interface PaymentTransactionRepository {

  PaymentTransaction save(PaymentTransaction transaction);

  Optional<PaymentTransaction> findByTransactionUuid(UUID transactionUuid);
}
