package com.teamon5.livepick.order.infrastructure.repository;

import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderEntity;
import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderItemEntity;
import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderShopEntity;
import com.teamon5.livepick.order.infrastructure.mysql.mapper.OrderEntityMapper;
import com.teamon5.livepick.order.infrastructure.mysql.repository.OrderItemJpaRepository;
import com.teamon5.livepick.order.infrastructure.mysql.repository.OrderJpaRepository;
import com.teamon5.livepick.order.infrastructure.mysql.repository.OrderShopJpaRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class OrderRepositoryImpl implements OrderRepository {

  private final OrderJpaRepository orderJpaRepository;
  private final OrderShopJpaRepository orderShopJpaRepository;
  private final OrderItemJpaRepository orderItemJpaRepository;

  // 하위 행은 주문·쇼핑몰의 생성 id가 있어야 저장할 수 있고, 반환하는 주문은 증가한 version을 가져야
  // 다음 저장에서 낙관적 락 충돌로 오인되지 않으므로 주문을 먼저 flush한다.
  @Override
  public Order save(Order order) {
    OrderEntity saved = orderJpaRepository.saveAndFlush(OrderEntityMapper.toEntity(order));
    List<OrderShopEntity> shops = new ArrayList<>();
    List<OrderItemEntity> items = new ArrayList<>();
    for (OrderShop shop : order.getShops()) {
      OrderShopEntity savedShop =
          orderShopJpaRepository.save(OrderEntityMapper.toEntity(shop, saved.getId()));
      shops.add(savedShop);
      items.addAll(orderItemJpaRepository.saveAll(shop.getItems().stream()
          .map(item -> OrderEntityMapper.toEntity(item, savedShop.getId()))
          .toList()));
    }
    return OrderEntityMapper.toDomain(saved, shops, items);
  }

  @Override
  public Optional<Order> findByOrderUuid(UUID orderUuid) {
    return orderJpaRepository.findByOrderUuid(orderUuid).map(this::load);
  }

  private Order load(OrderEntity order) {
    List<OrderShopEntity> shops =
        orderShopJpaRepository.findAllByOrderIdOrderByIdAsc(order.getId());
    List<OrderItemEntity> items = orderItemJpaRepository.findAllByOrderShopIdInOrderByIdAsc(
        shops.stream().map(OrderShopEntity::getId).toList());
    return OrderEntityMapper.toDomain(order, shops, items);
  }
}
