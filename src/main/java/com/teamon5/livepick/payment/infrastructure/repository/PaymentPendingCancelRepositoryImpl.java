package com.teamon5.livepick.payment.infrastructure.repository;

import com.teamon5.livepick.payment.domain.enums.PaymentPendingCancelStatus;
import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.model.PaymentPendingCancel;
import com.teamon5.livepick.payment.domain.repository.PaymentPendingCancelRepository;
import com.teamon5.livepick.payment.infrastructure.mysql.mapper.PaymentPendingCancelEntityMapper;
import com.teamon5.livepick.payment.infrastructure.mysql.repository.PaymentPendingCancelJpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PaymentPendingCancelRepositoryImpl implements PaymentPendingCancelRepository {

  private final PaymentPendingCancelJpaRepository paymentPendingCancelJpaRepository;

  // 버전 충돌과 유니크 위반을 커밋 전에 드러내려고 바로 flush한다.
  @Override
  public PaymentPendingCancel save(PaymentPendingCancel pendingCancel) {
    return PaymentPendingCancelEntityMapper.toDomain(paymentPendingCancelJpaRepository
        .saveAndFlush(PaymentPendingCancelEntityMapper.toEntity(pendingCancel)));
  }

  @Override
  public Optional<PaymentPendingCancel> findById(Long id) {
    return paymentPendingCancelJpaRepository.findById(id)
        .map(PaymentPendingCancelEntityMapper::toDomain);
  }

  @Override
  public boolean existsByCancelRequestUuid(UUID cancelRequestUuid) {
    return paymentPendingCancelJpaRepository.existsByCancelRequestUuid(cancelRequestUuid);
  }

  @Override
  public List<Long> findWaitingIdsOfSettledPayments(int limit) {
    return paymentPendingCancelJpaRepository.findWaitingIds(PaymentPendingCancelStatus.WAITING,
        PaymentStatus.PROCESSING, PageRequest.of(0, limit));
  }
}
