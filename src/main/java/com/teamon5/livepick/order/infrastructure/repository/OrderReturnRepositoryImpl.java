package com.teamon5.livepick.order.infrastructure.repository;

import com.teamon5.livepick.order.domain.enums.ReturnStatus;
import com.teamon5.livepick.order.domain.model.OrderReturn;
import com.teamon5.livepick.order.domain.repository.OrderReturnRepository;
import com.teamon5.livepick.order.infrastructure.mysql.mapper.OrderReturnEntityMapper;
import com.teamon5.livepick.order.infrastructure.mysql.repository.OrderReturnJpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class OrderReturnRepositoryImpl implements OrderReturnRepository {

  private static final List<ReturnStatus> OPEN_STATUSES =
      List.of(ReturnStatus.REQUESTED, ReturnStatus.APPROVED);

  private final OrderReturnJpaRepository orderReturnJpaRepository;

  @Override
  public OrderReturn save(OrderReturn orderReturn) {
    return OrderReturnEntityMapper.toDomain(orderReturnJpaRepository.saveAndFlush(
        OrderReturnEntityMapper.toEntity(orderReturn)));
  }

  @Override
  public Optional<OrderReturn> findByReturnUuid(UUID returnUuid) {
    return orderReturnJpaRepository.findByReturnUuid(returnUuid)
        .map(OrderReturnEntityMapper::toDomain);
  }

  @Override
  public Optional<OrderReturn> findOpenByOrderShopUuid(UUID orderShopUuid) {
    return orderReturnJpaRepository.findFirstByOrderShopUuidAndStatusInOrderByIdDesc(
        orderShopUuid, OPEN_STATUSES).map(OrderReturnEntityMapper::toDomain);
  }

  @Override
  public List<OrderReturn> findAllByOrderShopUuids(Collection<UUID> orderShopUuids) {
    if (orderShopUuids.isEmpty()) {
      return List.of();
    }
    return orderReturnJpaRepository.findAllByOrderShopUuidInOrderByIdDesc(orderShopUuids).stream()
        .map(OrderReturnEntityMapper::toDomain)
        .toList();
  }

  @Override
  public Optional<OrderReturn> findLatestByOrderShopUuid(UUID orderShopUuid) {
    return orderReturnJpaRepository.findFirstByOrderShopUuidOrderByIdDesc(orderShopUuid)
        .map(OrderReturnEntityMapper::toDomain);
  }
}
