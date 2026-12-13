package com.teamon5.livepick.payment.infrastructure.repository;

import com.teamon5.livepick.payment.domain.enums.PaymentOutboxStatus;
import com.teamon5.livepick.payment.domain.model.PaymentOutboxEvent;
import com.teamon5.livepick.payment.domain.repository.PaymentOutboxEventRepository;
import com.teamon5.livepick.payment.infrastructure.mysql.mapper.PaymentOutboxEventEntityMapper;
import com.teamon5.livepick.payment.infrastructure.mysql.repository.PaymentOutboxEventJpaRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
public class PaymentOutboxEventRepositoryImpl implements PaymentOutboxEventRepository {

  private final PaymentOutboxEventJpaRepository paymentOutboxEventJpaRepository;

  @Override
  public PaymentOutboxEvent save(PaymentOutboxEvent event) {
    return PaymentOutboxEventEntityMapper.toDomain(
        paymentOutboxEventJpaRepository.save(PaymentOutboxEventEntityMapper.toEntity(event)));
  }

  @Override
  public Optional<PaymentOutboxEvent> findByEventId(UUID eventId) {
    return paymentOutboxEventJpaRepository.findByEventId(eventId)
        .map(PaymentOutboxEventEntityMapper::toDomain);
  }

  @Override
  public List<PaymentOutboxEvent> findDue(LocalDateTime now, int limit) {
    return paymentOutboxEventJpaRepository.findDue(PaymentOutboxStatus.PENDING, now,
            PageRequest.of(0, limit)).stream()
        .map(PaymentOutboxEventEntityMapper::toDomain)
        .toList();
  }

  @Override
  @Transactional
  public boolean claim(UUID eventId, LocalDateTime now, LocalDateTime leaseUntil) {
    return paymentOutboxEventJpaRepository.claim(eventId, PaymentOutboxStatus.PENDING, now,
        leaseUntil) == 1;
  }
}
