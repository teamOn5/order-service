package com.teamon5.livepick.payment.infrastructure.repository;

import com.teamon5.livepick.payment.domain.repository.PaymentProcessedEventRepository;
import com.teamon5.livepick.payment.infrastructure.mysql.repository.PaymentProcessedEventJpaRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PaymentProcessedEventRepositoryImpl implements PaymentProcessedEventRepository {

  private final PaymentProcessedEventJpaRepository paymentProcessedEventJpaRepository;

  @Override
  public boolean markProcessed(UUID eventId, String eventType) {
    return paymentProcessedEventJpaRepository.insertIgnore(eventId.toString(), eventType) == 1;
  }
}
