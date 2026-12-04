package com.teamon5.livepick.ordercompensation.infrastructure.repository;

import com.teamon5.livepick.ordercompensation.domain.model.OrderCompensation;
import com.teamon5.livepick.ordercompensation.domain.repository.OrderCompensationRepository;
import com.teamon5.livepick.ordercompensation.infrastructure.mysql.mapper.OrderCompensationEntityMapper;
import com.teamon5.livepick.ordercompensation.infrastructure.mysql.repository.OrderCompensationJpaRepository;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationStatus;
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
public class OrderCompensationRepositoryImpl implements OrderCompensationRepository {

  private final OrderCompensationJpaRepository orderCompensationJpaRepository;

  @Override
  public OrderCompensation save(OrderCompensation compensation) {
    return OrderCompensationEntityMapper.toDomain(orderCompensationJpaRepository.save(
        OrderCompensationEntityMapper.toEntity(compensation)));
  }

  @Override
  public Optional<OrderCompensation> findByCompensationUuid(UUID compensationUuid) {
    return orderCompensationJpaRepository.findByCompensationUuid(compensationUuid)
        .map(OrderCompensationEntityMapper::toDomain);
  }

  @Override
  public List<OrderCompensation> findDue(LocalDateTime now, int limit) {
    return orderCompensationJpaRepository.findDue(CompensationStatus.PENDING, now,
            PageRequest.of(0, limit)).stream()
        .map(OrderCompensationEntityMapper::toDomain)
        .toList();
  }

  @Override
  @Transactional
  public boolean claim(UUID compensationUuid, LocalDateTime now, LocalDateTime leaseUntil) {
    return orderCompensationJpaRepository.claim(compensationUuid, CompensationStatus.PENDING,
        now, leaseUntil) == 1;
  }
}
