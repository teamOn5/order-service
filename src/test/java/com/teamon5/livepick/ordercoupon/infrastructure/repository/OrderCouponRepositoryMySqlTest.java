package com.teamon5.livepick.ordercoupon.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.domain.enums.CouponIssuerType;
import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import com.teamon5.livepick.ordercoupon.domain.model.OrderCoupon;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

// 운영 DDL의 할인 정책 CHECK 제약과 DECIMAL(5,2) 정률을 실제 MySQL로 확인한다.
@Import({OrderRepositoryImpl.class, OrderCouponRepositoryImpl.class})
class OrderCouponRepositoryMySqlTest extends MySqlIntegrationTest {

  @Autowired
  private OrderRepositoryImpl orderRepository;

  @Autowired
  private OrderCouponRepositoryImpl orderCouponRepository;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 정액과_정률_쿠폰_스냅샷을_저장하고_같은_값으로_조회한다() {
    Order order = orderRepository.save(newOrder());
    Long orderShopId = order.getShops().get(0).getId();
    OrderCoupon fixed = coupon(order.getId(), orderShopId, DiscountPolicy.fixed(5_000L, 30_000L),
        5_000L);
    OrderCoupon percent = coupon(order.getId(), orderShopId,
        DiscountPolicy.percent(new BigDecimal("12.5"), 10_000L, 0L), 1_250L);

    orderCouponRepository.saveAll(List.of(fixed, percent));
    List<OrderCoupon> found = orderCouponRepository.findAllByOrderId(order.getId());

    assertThat(found).usingRecursiveComparison().ignoringFields("id")
        .isEqualTo(List.of(fixed, percent));
  }

  @Test
  void 정액_쿠폰에_정률이_함께_있으면_DB가_거절한다() {
    Order order = orderRepository.save(newOrder());

    assertThatThrownBy(() -> jdbcTemplate.update("""
        INSERT INTO order_coupons (order_id, coupon_uuid, issued_coupon_uuid, issuer_type,
          coupon_name, discount_type, fixed_discount_amount, discount_rate,
          minimum_order_amount, discount_amount)
        VALUES (?, ?, ?, 'SELLER', '쿠폰', 'FIXED', 1000, 10.00, 0, 1000)
        """, order.getId(), UUID.randomUUID().toString(), UUID.randomUUID().toString()))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("ck_order_coupons_discount");
  }

  private OrderCoupon coupon(Long orderId, Long orderShopId, DiscountPolicy policy,
      long discountAmount) {
    return OrderCoupon.create(orderId, orderShopId, UUID.randomUUID(), UUID.randomUUID(),
        CouponIssuerType.SELLER, "쇼핑몰 쿠폰", null, policy, discountAmount);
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
