package com.teamon5.livepick.order.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.msa.common.core.page.PageResult;
import com.teamon5.livepick.order.domain.enums.CancelReason;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.order.domain.model.SellerOrder;
import java.time.LocalDateTime;
import java.util.Arrays;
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
class OrderRepositorySellerSearchTest {

  private static final LocalDateTime DAY1 = LocalDateTime.of(2026, 12, 1, 10, 0);

  @Autowired
  private OrderRepositoryImpl orderRepository;

  @Autowired
  private TestEntityManager entityManager;

  @Test
  void 결제된_내_쇼핑몰_주문만_최신순으로_주문_정보와_상품을_담아_조회한다() {
    UUID shop = UUID.randomUUID();
    UUID otherShop = UUID.randomUUID();
    Order older = paid(save(DAY1, shop, otherShop));
    Order latest = paid(save(DAY1.plusDays(1), shop));
    save(DAY1.plusDays(2), shop);
    paid(save(DAY1.plusDays(3), otherShop));
    flushAndClear();

    PageResult<SellerOrder> result =
        orderRepository.findAllByShopAfterPayment(shop, null, null, null, null, 0, 20);

    assertThat(result.totalElements()).isEqualTo(2);
    assertThat(result.content()).extracting(SellerOrder::orderUuid)
        .containsExactly(latest.getOrderUuid(), older.getOrderUuid());
    SellerOrder first = result.content().get(1);
    assertThat(first.orderNumber()).isEqualTo(older.getOrderNumber());
    assertThat(first.orderStatus()).isEqualTo(OrderStatus.PAID);
    assertThat(first.orderedAt()).isEqualTo(DAY1);
    assertThat(first.paidAt()).isEqualTo(DAY1);
    assertThat(first.receiver()).isEqualTo(older.getReceiver());
    assertThat(first.shop().getShopUuid()).isEqualTo(shop);
    assertThat(first.shop().getDeliveryStatus()).isEqualTo(DeliveryStatus.READY_FOR_SHIPPING);
    assertThat(first.shop().getItems()).singleElement()
        .satisfies(item -> assertThat(item.getProduct().name()).isEqualTo("상품"));
  }

  @Test
  void 주문_상태_배송_상태_주문일_기간으로_거르고_기간_끝은_포함하지_않는다() {
    UUID shop = UUID.randomUUID();
    paid(save(DAY1, shop));
    Order cancelRequested = paid(save(DAY1.plusDays(1), shop));
    cancelRequested.requestCancel(UUID.randomUUID(), CancelReason.BUYER_REQUEST);
    orderRepository.save(cancelRequested);
    paid(save(DAY1.plusDays(2), shop));
    flushAndClear();

    PageResult<SellerOrder> byOrderStatus = orderRepository.findAllByShopAfterPayment(shop,
        OrderStatus.CANCEL_REQUESTED, null, null, null, 0, 20);
    PageResult<SellerOrder> byDeliveryStatus = orderRepository.findAllByShopAfterPayment(shop,
        null, DeliveryStatus.IN_DELIVERY, null, null, 0, 20);
    PageResult<SellerOrder> byPeriod = orderRepository.findAllByShopAfterPayment(shop, null,
        DeliveryStatus.READY_FOR_SHIPPING, DAY1.plusDays(1), DAY1.plusDays(2), 0, 20);

    assertThat(byOrderStatus.content()).extracting(SellerOrder::orderUuid)
        .containsExactly(cancelRequested.getOrderUuid());
    assertThat(byDeliveryStatus.content()).isEmpty();
    assertThat(byPeriod.content()).extracting(SellerOrder::orderUuid)
        .containsExactly(cancelRequested.getOrderUuid());
  }

  @Test
  void 쇼핑몰_주문_단건은_해당_쇼핑몰의_주문일_때만_조회한다() {
    UUID shop = UUID.randomUUID();
    UUID otherShop = UUID.randomUUID();
    Order order = paid(save(DAY1, shop, otherShop));
    UUID mine = order.getShops().get(0).getOrderShopUuid();
    UUID others = order.getShops().get(1).getOrderShopUuid();
    flushAndClear();

    assertThat(orderRepository.findByShopAndOrderShopUuid(shop, mine))
        .hasValueSatisfying(found -> {
          assertThat(found.orderUuid()).isEqualTo(order.getOrderUuid());
          assertThat(found.shop().getOrderShopUuid()).isEqualTo(mine);
        });
    assertThat(orderRepository.findByShopAndOrderShopUuid(shop, others)).isEmpty();
    assertThat(orderRepository.findByShopAndOrderShopUuid(shop, UUID.randomUUID())).isEmpty();
  }

  private Order save(LocalDateTime orderedAt, UUID... shopUuids) {
    List<OrderShop> shops = Arrays.stream(shopUuids)
        .map(shopUuid -> OrderShop.create(shopUuid, "쇼핑몰", null, 0L, null, "문 앞",
            List.of(OrderItem.create(UUID.randomUUID(), null, null, PurchaseSource.productPage(),
                new ProductSnapshot("상품", null, null, null), 1_000L, 1_000L, 1, 0L))))
        .toList();
    Receiver receiver = new Receiver("홍길동", "010", "06236", "서울", "101호", null, null);
    return orderRepository.save(Order.create(UUID.randomUUID(), UUID.randomUUID().toString(),
        "ORD" + System.nanoTime(), OrderSource.DIRECT, null, receiver, shops, orderedAt));
  }

  private Order paid(Order order) {
    order.markPaid(order.getOrderedAt());
    return orderRepository.save(order);
  }

  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }
}
