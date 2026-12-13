package com.teamon5.livepick.order.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.teamon5.livepick.order.domain.enums.CancelReason;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.enums.PurchaseChannel;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@ActiveProfiles("test")
@Import(OrderRepositoryImpl.class)
class OrderRepositoryImplTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 10, 0);

  @Autowired
  private OrderRepositoryImpl orderRepository;

  @Autowired
  private TestEntityManager entityManager;

  @Test
  void 주문을_저장하면_쇼핑몰과_상품까지_같은_값으로_복원된다() {
    UUID liveUuid = UUID.randomUUID();
    Order order = newOrder(
        shop(3_000L, item(new PurchaseSource(PurchaseChannel.LIVE, liveUuid, "라이브"), 2)),
        shop(0L, item(PurchaseSource.productPage(), 1), item(PurchaseSource.productPage(), 3)));

    Order saved = orderRepository.save(order);
    flushAndClear();
    Order found = orderRepository.findByOrderUuid(order.getOrderUuid()).orElseThrow();

    assertThat(found.getId()).isEqualTo(saved.getId()).isNotNull();
    assertThat(found.getVersion()).isZero();
    assertThat(found).usingRecursiveComparison().isEqualTo(saved);
    assertThat(found).usingRecursiveComparison().ignoringFields("id", "version", "shops")
        .isEqualTo(order);
    assertThat(found.getShops()).extracting(OrderShop::getOrderShopUuid)
        .containsExactlyElementsOf(order.getShops().stream()
            .map(OrderShop::getOrderShopUuid).toList());
    assertThat(found.getShops().get(1).getItems()).hasSize(2);
    assertThat(found.getShops().get(0).getItems().get(0).getPurchaseSource())
        .isEqualTo(new PurchaseSource(PurchaseChannel.LIVE, liveUuid, "라이브"));
  }

  @Test
  void 상태를_바꿔_저장하면_쇼핑몰과_상품_상태가_함께_반영되고_버전이_오른다() {
    Order saved = orderRepository.save(newOrder(shop(0L, item(PurchaseSource.productPage(), 1))));

    saved.markPaid(NOW.plusMinutes(1));
    Order paid = orderRepository.save(saved);
    flushAndClear();
    Order found = orderRepository.findByOrderUuid(saved.getOrderUuid()).orElseThrow();

    assertThat(paid.getVersion()).isEqualTo(1L);
    assertThat(found.getStatus()).isEqualTo(OrderStatus.PAID);
    assertThat(found.getPaidAt()).isEqualTo(NOW.plusMinutes(1));
    assertThat(found.getVersion()).isEqualTo(1L);
    assertThat(found.getShops()).allSatisfy(shop -> {
      assertThat(shop.getDeliveryStatus()).isEqualTo(DeliveryStatus.READY_FOR_SHIPPING);
      assertThat(shop.getItems()).extracting(OrderItem::getStatus)
          .containsOnly(OrderItemStatus.PAID);
    });
  }

  @Test
  void 먼저_저장된_변경이_있으면_이전_버전의_주문은_저장할_수_없다() {
    UUID orderUuid = orderRepository.save(newOrder(shop(0L, item(PurchaseSource.productPage(), 1))))
        .getOrderUuid();
    flushAndClear();
    Order paymentSide = orderRepository.findByOrderUuid(orderUuid).orElseThrow();
    Order cancelSide = orderRepository.findByOrderUuid(orderUuid).orElseThrow();

    paymentSide.markPaid(NOW);
    orderRepository.save(paymentSide);
    cancelSide.requestCancel(UUID.randomUUID(), CancelReason.BUYER_REQUEST);

    assertThatThrownBy(() -> orderRepository.save(cancelSide))
        .isInstanceOf(OptimisticLockingFailureException.class);
  }

  @Test
  void 취소_요청_사유를_저장하고_취소가_끝나면_지운다() {
    UUID orderUuid = orderRepository.save(newOrder(shop(0L, item(PurchaseSource.productPage(), 1))))
        .getOrderUuid();
    UUID cancelRequest = UUID.randomUUID();
    Order order = orderRepository.findByOrderUuid(orderUuid).orElseThrow();
    order.requestCancel(cancelRequest, CancelReason.SELLER_REQUEST);
    orderRepository.save(order);
    flushAndClear();

    Order requested = orderRepository.findByOrderUuid(orderUuid).orElseThrow();
    assertThat(requested.getCancelReason()).isEqualTo(CancelReason.SELLER_REQUEST);

    requested.confirmCancel(cancelRequest, 0L, NOW);
    orderRepository.save(requested);
    flushAndClear();

    Order canceled = orderRepository.findByOrderUuid(orderUuid).orElseThrow();
    assertThat(canceled.getStatus()).isEqualTo(OrderStatus.CANCELED);
    assertThat(canceled.getCancelReason()).isNull();
  }

  @Test
  void 없는_주문은_빈_값으로_조회된다() {
    assertThat(orderRepository.findByOrderUuid(UUID.randomUUID())).isEmpty();
  }

  @Test
  void 회원과_멱등키로_주문을_찾는다() {
    Order saved = orderRepository.save(newOrder(shop(0L,
        item(PurchaseSource.productPage(), 1))));
    flushAndClear();

    assertThat(orderRepository.findByAccountAndIdempotencyKey(saved.getAccountUuid(),
        saved.getIdempotencyKey())).get().extracting(Order::getOrderUuid)
        .isEqualTo(saved.getOrderUuid());
    assertThat(orderRepository.findByAccountAndIdempotencyKey(UUID.randomUUID(),
        saved.getIdempotencyKey())).isEmpty();
  }

  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }

  private Order newOrder(OrderShop... shops) {
    Receiver receiver = new Receiver("홍길동", "010-1234-5678", "06236", "서울시 강남구 테헤란로 1",
        "101호", "집", UUID.randomUUID());
    return Order.create(UUID.randomUUID(), UUID.randomUUID().toString(),
        "ORD" + System.nanoTime(), OrderSource.DIRECT, "홍길동", receiver, List.of(shops), NOW);
  }

  private OrderShop shop(long deliveryFee, OrderItem... items) {
    return OrderShop.create(UUID.randomUUID(), "쇼핑몰", "https://img/shop.png", deliveryFee,
        "{\"baseFee\":3000}", "문 앞", List.of(items));
  }

  private OrderItem item(PurchaseSource source, int quantity) {
    return OrderItem.create(UUID.randomUUID(), UUID.randomUUID(), null, source,
        new ProductSnapshot("상품", "빨강", "요약", "https://img/p.png"), 12_000L, 10_000L,
        quantity, 500L);
  }
}
