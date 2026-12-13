package com.teamon5.livepick.payment.infrastructure.repository;

import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import com.teamon5.livepick.payment.infrastructure.mysql.mapper.PaymentEntityMapper;
import com.teamon5.livepick.payment.infrastructure.mysql.repository.PaymentJpaRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PaymentRepositoryImpl implements PaymentRepository {

  private final PaymentJpaRepository paymentJpaRepository;

  // 버전 충돌과 유니크 위반을 커밋 전에 드러내려고 바로 flush한다.
  @Override
  public Payment save(Payment payment) {
    return PaymentEntityMapper.toDomain(
        paymentJpaRepository.saveAndFlush(PaymentEntityMapper.toEntity(payment)));
  }

  @Override
  public Optional<Payment> findByPaymentUuid(UUID paymentUuid) {
    return paymentJpaRepository.findByPaymentUuid(paymentUuid)
        .map(PaymentEntityMapper::toDomain);
  }

  @Override
  public Optional<Payment> findByOrderUuid(UUID orderUuid) {
    return paymentJpaRepository.findByOrderUuid(orderUuid).map(PaymentEntityMapper::toDomain);
  }

  @Override
  public Optional<Payment> findById(Long id) {
    return paymentJpaRepository.findById(id).map(PaymentEntityMapper::toDomain);
  }

  @Override
  public List<UUID> findExpiredReadyPaymentUuids(LocalDateTime now, int limit) {
    return paymentJpaRepository.findPaymentUuidsExpiredAt(PaymentStatus.READY, now,
        PageRequest.of(0, limit));
  }
}
