package com.teamon5.livepick.payment.infrastructure.repository;

import com.teamon5.livepick.payment.domain.enums.PaymentTransactionStatus;
import com.teamon5.livepick.payment.domain.enums.PaymentTransactionType;
import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import com.teamon5.livepick.payment.domain.repository.PaymentTransactionRepository;
import com.teamon5.livepick.payment.infrastructure.mysql.mapper.PaymentTransactionEntityMapper;
import com.teamon5.livepick.payment.infrastructure.mysql.repository.PaymentTransactionJpaRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PaymentTransactionRepositoryImpl implements PaymentTransactionRepository {

  private final PaymentTransactionJpaRepository paymentTransactionJpaRepository;

  // 같은 취소 요청의 중복 거래(cancel_request_uuid 유니크 위반)를 커밋 전에 드러내려고 바로 flush한다.
  @Override
  public PaymentTransaction save(PaymentTransaction transaction) {
    return PaymentTransactionEntityMapper.toDomain(paymentTransactionJpaRepository.saveAndFlush(
        PaymentTransactionEntityMapper.toEntity(transaction)));
  }

  @Override
  public Optional<PaymentTransaction> findByTransactionUuid(UUID transactionUuid) {
    return paymentTransactionJpaRepository.findByTransactionUuid(transactionUuid)
        .map(PaymentTransactionEntityMapper::toDomain);
  }

  @Override
  public Optional<PaymentTransaction> findByCancelRequestUuid(UUID cancelRequestUuid) {
    return paymentTransactionJpaRepository.findByCancelRequestUuid(cancelRequestUuid)
        .map(PaymentTransactionEntityMapper::toDomain);
  }

  @Override
  public Optional<PaymentTransaction> findSucceededApproval(Long paymentId) {
    return paymentTransactionJpaRepository.findFirstByPaymentIdAndTypeAndStatus(paymentId,
            PaymentTransactionType.APPROVE, PaymentTransactionStatus.SUCCEEDED)
        .map(PaymentTransactionEntityMapper::toDomain);
  }

  @Override
  public List<UUID> findReconcileTargetUuids(LocalDateTime now, int limit) {
    return paymentTransactionJpaRepository.findReconcileTargets(
        PaymentTransaction.MAX_RECONCILE_COUNT, now,
        List.of(PaymentTransactionStatus.UNKNOWN, PaymentTransactionStatus.PROCESSING),
        PageRequest.of(0, limit));
  }
}
