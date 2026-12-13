package com.teamon5.livepick.order.infrastructure.repository;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toMap;

import com.msa.common.core.page.PageResult;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.SellerOrder;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderEntity;
import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderItemEntity;
import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderShopEntity;
import com.teamon5.livepick.order.infrastructure.mysql.mapper.OrderEntityMapper;
import com.teamon5.livepick.order.infrastructure.mysql.repository.OrderItemJpaRepository;
import com.teamon5.livepick.order.infrastructure.mysql.repository.OrderJpaRepository;
import com.teamon5.livepick.order.infrastructure.mysql.repository.OrderShopJpaRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class OrderRepositoryImpl implements OrderRepository {

  private static final Sort LATEST_FIRST =
      Sort.by(Sort.Direction.DESC, "orderedAt").and(Sort.by(Sort.Direction.DESC, "id"));
  private static final Sort SHOP_LATEST_FIRST =
      Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));

  private final OrderJpaRepository orderJpaRepository;
  private final OrderShopJpaRepository orderShopJpaRepository;
  private final OrderItemJpaRepository orderItemJpaRepository;
  private final EntityManager entityManager;

  // 하위 행은 주문·쇼핑몰의 생성 id가 있어야 저장할 수 있고, 반환하는 주문은 증가한 version을 가져야
  // 다음 저장에서 낙관적 락 충돌로 오인되지 않으므로 주문을 먼저 flush한다.
  @Override
  public Order save(Order order) {
    OrderEntity saved = orderJpaRepository.saveAndFlush(OrderEntityMapper.toEntity(order));
    if (order.getVersion() != null && order.getVersion().equals(saved.getVersion())) {
      incrementVersion(saved);
    }
    List<OrderShopEntity> shops = new ArrayList<>();
    List<OrderItemEntity> items = new ArrayList<>();
    for (OrderShop shop : order.getShops()) {
      OrderShopEntity savedShop =
          orderShopJpaRepository.save(OrderEntityMapper.toEntity(shop, saved.getId(),
              order.getOrderedAt()));
      shops.add(savedShop);
      items.addAll(orderItemJpaRepository.saveAll(shop.getItems().stream()
          .map(item -> OrderEntityMapper.toEntity(item, savedShop.getId()))
          .toList()));
    }
    return OrderEntityMapper.toDomain(saved, shops, items);
  }

  // 배송 변경처럼 orders 행이 그대로여도 version을 올려, 같은 주문의 모든 변경을 낙관적 락으로 직렬화한다.
  // 그러지 않으면 발송과 취소 요청이 동시에 성공해 취소 요청 중인 주문이 배송 중이 될 수 있다.
  private void incrementVersion(OrderEntity order) {
    if (orderJpaRepository.incrementVersion(order.getId(), order.getVersion()) == 0) {
      throw new ObjectOptimisticLockingFailureException(OrderEntity.class, order.getId());
    }
    entityManager.refresh(order);
  }

  @Override
  public Optional<Order> findByOrderUuid(UUID orderUuid) {
    return orderJpaRepository.findByOrderUuid(orderUuid)
        .flatMap(order -> loadAll(List.of(order)).stream().findFirst());
  }

  @Override
  public Optional<Order> findByAccountAndIdempotencyKey(UUID accountUuid,
      String idempotencyKey) {
    return orderJpaRepository.findByAccountUuidAndIdempotencyKey(accountUuid, idempotencyKey)
        .flatMap(order -> loadAll(List.of(order)).stream().findFirst());
  }

  @Override
  public PageResult<Order> findAllByAccount(UUID accountUuid, OrderStatus status,
      LocalDateTime orderedFrom, LocalDateTime orderedTo, int page, int size) {
    Page<OrderEntity> orders = orderJpaRepository.searchByAccount(accountUuid, status,
        orderedFrom, orderedTo, PageRequest.of(page, size, LATEST_FIRST));
    return PageResult.of(loadAll(orders.getContent()), page, size, orders.getTotalElements());
  }

  @Override
  public PageResult<SellerOrder> findAllByShopAfterPayment(UUID shopUuid,
      OrderStatus orderStatus, DeliveryStatus deliveryStatus, LocalDateTime orderedFrom,
      LocalDateTime orderedTo, int page, int size) {
    Page<OrderShopEntity> shops = orderShopJpaRepository.searchByShop(shopUuid,
        DeliveryStatus.BEFORE_PAYMENT, orderStatus, deliveryStatus, orderedFrom, orderedTo,
        PageRequest.of(page, size, SHOP_LATEST_FIRST));
    return PageResult.of(loadSellerOrders(shops.getContent()), page, size,
        shops.getTotalElements());
  }

  @Override
  public Optional<SellerOrder> findByShopAndOrderShopUuid(UUID shopUuid, UUID orderShopUuid) {
    return orderShopJpaRepository.findByOrderShopUuid(orderShopUuid)
        .filter(shop -> shop.getShopUuid().equals(shopUuid))
        .flatMap(shop -> loadSellerOrders(List.of(shop)).stream().findFirst());
  }

  @Override
  public List<UUID> findAutoCompletableOrderUuids(LocalDateTime deliveredBefore, int limit) {
    return orderJpaRepository.findCompletableOrderUuids(OrderStatus.PAID,
        DeliveryStatus.DELIVERED, deliveredBefore, PageRequest.of(0, limit));
  }

  @Override
  public List<UUID> findOrderUuidsByAccountAndStatus(UUID accountUuid, OrderStatus status) {
    return orderJpaRepository.findOrderUuidsByAccountAndStatus(accountUuid, status);
  }

  // 쇼핑몰 주문 수와 관계없이 주문·상품을 각각 한 번의 IN 조회로 읽는다.
  private List<SellerOrder> loadSellerOrders(List<OrderShopEntity> shops) {
    if (shops.isEmpty()) {
      return List.of();
    }
    Map<Long, OrderEntity> orders = orderJpaRepository.findAllById(
            shops.stream().map(OrderShopEntity::getOrderId).distinct().toList()).stream()
        .collect(toMap(OrderEntity::getId, Function.identity()));
    Map<Long, List<OrderItemEntity>> itemsByShop = orderItemJpaRepository
        .findAllByOrderShopIdInOrderByIdAsc(shops.stream().map(OrderShopEntity::getId).toList())
        .stream()
        .collect(groupingBy(OrderItemEntity::getOrderShopId));
    return shops.stream()
        .map(shop -> OrderEntityMapper.toSellerOrder(orders.get(shop.getOrderId()), shop,
            itemsByShop.getOrDefault(shop.getId(), List.of())))
        .toList();
  }

  // 주문 수와 관계없이 쇼핑몰·상품을 각각 한 번의 IN 조회로 읽어 주문별로 묶는다.
  private List<Order> loadAll(List<OrderEntity> orders) {
    if (orders.isEmpty()) {
      return List.of();
    }
    List<OrderShopEntity> shops = orderShopJpaRepository.findAllByOrderIdInOrderByIdAsc(
        orders.stream().map(OrderEntity::getId).toList());
    List<OrderItemEntity> items = shops.isEmpty() ? List.of()
        : orderItemJpaRepository.findAllByOrderShopIdInOrderByIdAsc(
            shops.stream().map(OrderShopEntity::getId).toList());
    Map<Long, List<OrderShopEntity>> shopsByOrder =
        shops.stream().collect(groupingBy(OrderShopEntity::getOrderId));
    return orders.stream()
        .map(order -> OrderEntityMapper.toDomain(order,
            shopsByOrder.getOrDefault(order.getId(), List.of()), items))
        .toList();
  }
}
