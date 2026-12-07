package com.teamon5.livepick.ordercoupon.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.client.dto.CouponQuote;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponCommand;
import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@Import({OrderRepositoryImpl.class, OrderCouponRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class})
class OrderCouponCommandServiceConcurrencyTest extends MySqlIntegrationTest {

  private static final int REQUEST_COUNT = 10;

  @Autowired
  private OrderRepositoryImpl orderRepository;

  @Autowired
  private OrderCouponCommandService orderCouponCommandService;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 같은_주문에_같은_회원_쿠폰을_동시에_저장하면_한_건만_남는다() throws Exception {
    Order order = orderRepository.save(newOrder());
    OrderCouponCommand command = new OrderCouponCommand(order.getShops().get(0).getId(),
        CouponDiscount.from(new CouponQuote(UUID.randomUUID(), UUID.randomUUID(), "5천원 할인",
            null, DiscountPolicy.fixed(5_000L, 0L), 5_000L)));
    List<Callable<Void>> requests = new ArrayList<>();
    for (int i = 0; i < REQUEST_COUNT; i++) {
      requests.add(() -> {
        orderCouponCommandService.saveAppliedCoupons(order.getId(), List.of(command));
        return null;
      });
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).filteredOn(result -> result == null).hasSize(1);
    assertThat(results).filteredOn(result -> result != null).hasSize(REQUEST_COUNT - 1)
        .allMatch(DataIntegrityViolationException.class::isInstance);
    assertThat(jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM order_coupons WHERE order_id = ?", Long.class, order.getId()))
        .isEqualTo(1L);
  }

  private Order newOrder() {
    OrderItem item = OrderItem.create(UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("상품", null, null, null), 12_000L,
        10_000L, 1, 0L);
    OrderShop shop = OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, 3_000L, "{}", null,
        List.of(item));
    Receiver receiver = new Receiver("홍길동", "010-1234-5678", "06236", "서울시 강남구", null,
        null, null);
    return Order.create(UUID.randomUUID(), "idem", "ORD" + UUID.randomUUID().toString()
        .replace("-", "").substring(0, 20), OrderSource.DIRECT, null, receiver, List.of(shop),
        LocalDateTime.of(2026, 12, 4, 10, 0));
  }
}
