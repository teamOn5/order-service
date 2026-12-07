package com.teamon5.livepick.ordercoupon.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.ordercoupon.domain.enums.CouponIssuerType;
import com.teamon5.livepick.ordercoupon.domain.enums.CouponReservationStatus;
import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import com.teamon5.livepick.ordercoupon.domain.model.OrderCoupon;
import java.math.BigDecimal;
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
@Import(OrderCouponRepositoryImpl.class)
class OrderCouponRepositoryImplTest {

  @Autowired
  private OrderCouponRepositoryImpl orderCouponRepository;

  @Autowired
  private TestEntityManager entityManager;

  @Test
  void 주문에_적용한_쿠폰을_저장하고_같은_값으로_조회한다() {
    OrderCoupon shopCoupon = OrderCoupon.create(1L, 10L, UUID.randomUUID(), UUID.randomUUID(),
        CouponIssuerType.SELLER, "정액 쿠폰", null, DiscountPolicy.fixed(5_000L, 30_000L),
        5_000L);
    OrderCoupon orderCoupon = coupon(1L, null, CouponIssuerType.PLATFORM);

    List<OrderCoupon> saved = orderCouponRepository.saveAll(List.of(shopCoupon, orderCoupon));
    orderCouponRepository.saveAll(List.of(coupon(2L, null, CouponIssuerType.PLATFORM)));
    flushAndClear();
    List<OrderCoupon> found = orderCouponRepository.findAllByOrderId(1L);

    assertThat(found).hasSize(2);
    assertThat(found).usingRecursiveComparison().isEqualTo(saved);
    assertThat(found).usingRecursiveComparison().ignoringFields("id")
        .isEqualTo(List.of(shopCoupon, orderCoupon));
  }

  @Test
  void 예약_상태를_바꿔_저장하면_반영된다() {
    OrderCoupon saved = orderCouponRepository.saveAll(
        List.of(coupon(3L, null, CouponIssuerType.PLATFORM))).get(0);

    saved.confirm();
    orderCouponRepository.saveAll(List.of(saved));
    flushAndClear();

    assertThat(orderCouponRepository.findAllByOrderId(3L))
        .extracting(OrderCoupon::getReservationStatus)
        .containsExactly(CouponReservationStatus.CONFIRMED);
  }

  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }

  private OrderCoupon coupon(Long orderId, Long orderShopId, CouponIssuerType issuerType) {
    return OrderCoupon.create(orderId, orderShopId, UUID.randomUUID(), UUID.randomUUID(),
        issuerType, "쿠폰", "설명",
        DiscountPolicy.percent(new BigDecimal("12.5"), 10_000L, 0L), 1_000L);
  }
}
