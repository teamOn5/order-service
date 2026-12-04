package com.teamon5.livepick.ordercompensation.infrastructure.repository;

import com.teamon5.livepick.ordercompensation.domain.model.OrderCompensation;
import com.teamon5.livepick.ordercompensation.domain.repository.OrderCompensationRepository;
import com.teamon5.livepick.ordercompensation.infrastructure.mysql.mapper.OrderCompensationEntityMapper;
import com.teamon5.livepick.ordercompensation.infrastructure.mysql.repository.OrderCompensationJpaRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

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
}
