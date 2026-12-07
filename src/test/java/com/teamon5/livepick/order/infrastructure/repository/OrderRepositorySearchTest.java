package com.teamon5.livepick.order.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.msa.common.core.page.PageResult;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@ActiveProfiles("test")
@Import(OrderRepositoryImpl.class)
class OrderRepositorySearchTest {

  private static final LocalDateTime DAY1 = LocalDateTime.of(2026, 12, 1, 10, 0);
  private static final UUID ACCOUNT = UUID.randomUUID();

  @Autowired
  private OrderRepositoryImpl orderRepository;

  @Autowired
  private TestEntityManager entityManager;

  @Test
  void 내_주문만_최신_주문순으로_쇼핑몰과_상품까지_조회한다() {
    Order oldest = save(ACCOUNT, DAY1, 1);
    Order latest = save(ACCOUNT, DAY1.plusDays(2), 2);
    Order middle = save(ACCOUNT, DAY1.plusDays(1), 1);
    save(UUID.randomUUID(), DAY1.plusDays(3), 1);
    flushAndClear();

    PageResult<Order> result = orderRepository.findAllByAccount(ACCOUNT, null, null, null, 0, 20);

    assertThat(result.totalElements()).isEqualTo(3);
    assertThat(result.content()).extracting(Order::getOrderUuid)
        .containsExactly(latest.getOrderUuid(), middle.getOrderUuid(), oldest.getOrderUuid());
    assertThat(result.content().get(0).getShops()).hasSize(2)
        .allSatisfy(shop -> assertThat(shop.getItems()).hasSize(1));
    assertThat(result.content().get(0)).usingRecursiveComparison().isEqualTo(latest);
  }

  @Test
  void 상태와_주문일_기간으로_거르고_기간_끝은_포함하지_않는다() {
    UUID account = UUID.randomUUID();
    save(account, DAY1, 1);
    Order paid = save(account, DAY1.plusDays(1), 1);
    paid.markPaid(DAY1.plusDays(1));
    orderRepository.save(paid);
    save(account, DAY1.plusDays(2), 1);
    flushAndClear();

    PageResult<Order> byStatus =
        orderRepository.findAllByAccount(account, OrderStatus.PAID, null, null, 0, 20);
    PageResult<Order> byPeriod = orderRepository.findAllByAccount(account, null,
        DAY1.plusDays(1), DAY1.plusDays(2), 0, 20);

    assertThat(byStatus.content()).extracting(Order::getOrderUuid)
        .containsExactly(paid.getOrderUuid());
    assertThat(byPeriod.content()).extracting(Order::getOrderUuid)
        .containsExactly(paid.getOrderUuid());
  }

  @Test
  void 페이지_크기만큼_자르고_전체_개수와_다음_페이지_여부를_돌려준다() {
    UUID account = UUID.randomUUID();
    for (int i = 0; i < 3; i++) {
      save(account, DAY1.plusHours(i), 1);
    }
    flushAndClear();

    PageResult<Order> first = orderRepository.findAllByAccount(account, null, null, null, 0, 2);
    PageResult<Order> last = orderRepository.findAllByAccount(account, null, null, null, 1, 2);
    PageResult<Order> empty =
        orderRepository.findAllByAccount(UUID.randomUUID(), null, null, null, 0, 2);

    assertThat(first.content()).hasSize(2);
    assertThat(first.totalElements()).isEqualTo(3);
    assertThat(first.hasNext()).isTrue();
    assertThat(last.content()).hasSize(1);
    assertThat(last.hasNext()).isFalse();
    assertThat(empty.content()).isEmpty();
  }

  private Order save(UUID account, LocalDateTime orderedAt, int shopCount) {
    List<OrderShop> shops = new ArrayList<>();
    for (int i = 0; i < shopCount; i++) {
      shops.add(OrderShop.create(UUID.randomUUID(), "쇼핑몰" + i, null, 0L, null, null,
          List.of(OrderItem.create(UUID.randomUUID(), null, null, PurchaseSource.productPage(),
              new ProductSnapshot("상품", null, null, null), 1_000L, 1_000L, 1, 0L))));
    }
    Receiver receiver = new Receiver("홍길동", "010", "06236", "서울", null, null, null);
    return orderRepository.save(Order.create(account, UUID.randomUUID().toString(),
        "ORD" + System.nanoTime(), OrderSource.DIRECT, null, receiver, shops, orderedAt));
  }

  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }
}
