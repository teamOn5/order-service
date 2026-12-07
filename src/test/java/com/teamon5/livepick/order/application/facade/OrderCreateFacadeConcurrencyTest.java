package com.teamon5.livepick.order.application.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.application.client.dto.ProductOptionRef;
import com.teamon5.livepick.order.application.client.dto.StockItem;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand.ItemCommand;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand.ShopCommand;
import com.teamon5.livepick.order.application.dto.OrderCreateResult;
import com.teamon5.livepick.order.application.service.OrderCommandServiceImpl;
import com.teamon5.livepick.order.application.service.OrderPricingServiceImpl;
import com.teamon5.livepick.order.application.service.OrderReservationServiceImpl;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.infrastructure.client.local.LocalAddressClient;
import com.teamon5.livepick.order.infrastructure.client.local.LocalProductClient;
import com.teamon5.livepick.order.infrastructure.client.local.LocalShopClient;
import com.teamon5.livepick.order.infrastructure.client.local.LocalStockClient;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercompensation.application.service.OrderCompensationCommandServiceImpl;
import com.teamon5.livepick.ordercompensation.infrastructure.repository.OrderCompensationRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponReservationServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.client.local.LocalCouponClient;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

// local 메모리 재고·쿠폰과 실제 MySQL로 주문 생성 전체 흐름을 확인한다.
@Import({OrderCreateFacade.class, OrderCommandServiceImpl.class, OrderPricingServiceImpl.class,
    OrderReservationServiceImpl.class, OrderCouponReservationServiceImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCompensationCommandServiceImpl.class,
    OrderRepositoryImpl.class, OrderCouponRepositoryImpl.class,
    OrderCompensationRepositoryImpl.class, OrderEventPublishServiceImpl.class,
    OutboxEventRepositoryImpl.class, OrderCreateFacadeConcurrencyTest.LocalClients.class})
class OrderCreateFacadeConcurrencyTest extends MySqlIntegrationTest {

  private static final int REQUEST_COUNT = 10;
  private static final ProductOptionRef MUG = new ProductOptionRef(LocalProductClient.MUG, null);

  @Autowired
  private OrderCreateFacade facade;

  @Autowired
  private LocalStockClient stockClient;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 같은_멱등키로_동시에_주문하면_한_건만_저장되고_재고와_이벤트도_한_번만_남는다() throws Exception {
    UUID account = UUID.randomUUID();
    OrderCreateCommand command = mugOrder();
    List<Callable<OrderCreateResult>> requests = new ArrayList<>();
    for (int i = 0; i < REQUEST_COUNT; i++) {
      requests.add(() -> facade.create(account, "same-key", command));
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).containsOnlyNulls();
    assertThat(jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM orders WHERE account_uuid = ? AND idempotency_key = ?",
        Long.class, account.toString(), "same-key")).isEqualTo(1L);
    assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM order_outbox"
        + " WHERE event_type = 'OrderCreated' AND aggregate_uuid = (SELECT order_uuid FROM orders"
        + " WHERE account_uuid = ? AND idempotency_key = ?)", Long.class, account.toString(),
        "same-key")).isEqualTo(1L);
    UUID probe = UUID.randomUUID();
    stockClient.reserve(probe, List.of(new StockItem(MUG, LocalStockClient.MUG_STOCK - 1)));
    assertThatThrownBy(() -> stockClient.reserve(UUID.randomUUID(),
        List.of(new StockItem(MUG, 1))))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OrderErrorCode.OUT_OF_STOCK);
    stockClient.release(probe);
  }

  @Test
  void 쿠폰을_적용한_주문은_쿠폰_스냅샷까지_한_번에_저장된다() {
    OrderCreateResult result = facade.create(UUID.randomUUID(), "coupon-key",
        new OrderCreateCommand(OrderSource.DIRECT, null, List.of(new ShopCommand(
            LocalShopClient.ACTIVE_SHOP, LocalCouponClient.PERCENT_12_5, "문 앞",
            List.of(new ItemCommand(LocalProductClient.KNIT, LocalProductClient.KNIT_IVORY_M, 1,
                null, PurchaseSource.productPage()))))));

    Long orderId = result.order().getId();
    assertThat(result.created()).isTrue();
    assertThat(result.order().getTotalDiscountAmount()).isEqualTo(6_125L);
    assertThat(jdbcTemplate.queryForMap("SELECT order_shop_id, issued_coupon_uuid,"
        + " discount_amount, reservation_status FROM order_coupons WHERE order_id = ?", orderId))
        .containsEntry("order_shop_id", result.order().getShops().get(0).getId())
        .containsEntry("issued_coupon_uuid", LocalCouponClient.PERCENT_12_5.toString())
        .containsEntry("discount_amount", 6_125L)
        .containsEntry("reservation_status", "RESERVED");
    assertThat(jdbcTemplate.queryForObject(
        "SELECT coupon_discount_amount FROM order_items WHERE order_shop_id = ?", Long.class,
        result.order().getShops().get(0).getId())).isEqualTo(6_125L);
  }

  private static OrderCreateCommand mugOrder() {
    return new OrderCreateCommand(OrderSource.DIRECT, null, List.of(new ShopCommand(
        LocalShopClient.ACTIVE_SHOP, null, null, List.of(new ItemCommand(
            LocalProductClient.MUG, null, 1, null, PurchaseSource.productPage())))));
  }

  @TestConfiguration
  static class LocalClients {

    @Bean
    LocalShopClient localShopClient() {
      return new LocalShopClient();
    }

    @Bean
    LocalProductClient localProductClient() {
      return new LocalProductClient();
    }

    @Bean
    LocalAddressClient localAddressClient() {
      return new LocalAddressClient();
    }

    @Bean
    LocalStockClient localStockClient() {
      return new LocalStockClient();
    }

    @Bean
    LocalCouponClient localCouponClient() {
      return new LocalCouponClient();
    }
  }
}
