package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.orderRow;
import static org.assertj.core.api.Assertions.assertThat;

import com.msa.common.event.EventJson;
import com.msa.common.event.order.OrderCompletedEvent;
import com.msa.common.event.order.OrderEventType;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

// 배송 완료 시각은 DB에서 과거로 옮겨 7일 경과를 만든다.
@Import({OrderCompleteServiceImpl.class, OrderDeliveryServiceImpl.class,
    OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderAutoCompleteServiceTest extends MySqlIntegrationTest {

  private static final LocalDateTime CUTOFF = LocalDateTime.now().minusDays(7);

  @Autowired
  private OrderCompleteService completeService;

  @Autowired
  private OrderDeliveryService deliveryService;

  @Autowired
  private OrderCommandService commandService;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 모든_쇼핑몰이_기준_이전에_배송_완료된_주문만_시스템이_확정한다() {
    Order old = paidOrder(2);
    old.getShops().forEach(shop -> deliver(shop, CUTOFF.minusHours(1)));
    Order recentShop = paidOrder(2);
    deliver(recentShop.getShops().get(0), CUTOFF.minusDays(3));
    deliver(recentShop.getShops().get(1), CUTOFF.plusHours(1));
    Order shipping = paidOrder(1);
    ship(shipping.getShops().get(0));

    int completed = completeService.autoComplete(CUTOFF, 100);

    assertThat(completed).isGreaterThanOrEqualTo(1);
    assertThat(orderRow(jdbcTemplate, old)).containsEntry("status", "COMPLETED");
    assertThat(orderRow(jdbcTemplate, recentShop)).containsEntry("status", "PAID");
    assertThat(orderRow(jdbcTemplate, shipping)).containsEntry("status", "PAID");
    String payload = jdbcTemplate.queryForObject("SELECT payload FROM order_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = ?", String.class,
        old.getOrderUuid().toString(), OrderEventType.COMPLETED);
    assertThat(EventJson.fromJson(payload, OrderCompletedEvent.class).payload().completedBy())
        .isEqualTo("SYSTEM");
  }

  @Test
  void 구매자가_이미_확정한_주문은_다시_확정하지_않고_배치_크기만큼만_처리한다() {
    Order confirmed = paidOrder(1);
    deliver(confirmed.getShops().get(0), CUTOFF.minusDays(30));
    completeService.confirm(confirmed.getAccountUuid(), confirmed.getOrderUuid());
    // 다른 테스트가 남긴 확정 대상을 먼저 비워 배치 크기 검증에 섞이지 않게 한다.
    completeService.autoComplete(CUTOFF, 100);
    Order first = paidOrder(1);
    Order second = paidOrder(1);
    deliver(first.getShops().get(0), CUTOFF.minusDays(1));
    deliver(second.getShops().get(0), CUTOFF.minusDays(1));

    int completed = completeService.autoComplete(CUTOFF, 1);

    assertThat(completed).isOne();
    assertThat(countEvents(jdbcTemplate, confirmed, OrderEventType.COMPLETED)).isOne();
    assertThat(orderRow(jdbcTemplate, first)).containsEntry("status", "COMPLETED");
    assertThat(orderRow(jdbcTemplate, second)).containsEntry("status", "PAID");
  }

  private Order paidOrder(int shopCount) {
    return OrderCancelFixture.markPaid(orderRepository, transactionManager,
        OrderCancelFixture.saveOrder(commandService, transactionManager, shopCount));
  }

  private void ship(OrderShop shop) {
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.IN_DELIVERY, "CJ", "1234");
  }

  private void deliver(OrderShop shop, LocalDateTime deliveredAt) {
    ship(shop);
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.DELIVERED, null, null);
    jdbcTemplate.update("UPDATE order_shops SET delivered_at = ? WHERE order_shop_uuid = ?",
        deliveredAt, shop.getOrderShopUuid().toString());
  }
}
