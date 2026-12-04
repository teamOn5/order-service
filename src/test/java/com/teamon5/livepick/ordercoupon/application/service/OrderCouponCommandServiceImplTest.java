package com.teamon5.livepick.ordercoupon.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.teamon5.livepick.ordercoupon.application.client.dto.CouponQuote;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponCommand;
import com.teamon5.livepick.ordercoupon.domain.enums.CouponIssuerType;
import com.teamon5.livepick.ordercoupon.domain.enums.CouponReservationStatus;
import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import com.teamon5.livepick.ordercoupon.domain.model.OrderCoupon;
import com.teamon5.livepick.ordercoupon.domain.repository.OrderCouponRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderCouponCommandServiceImplTest {

  @Mock
  private OrderCouponRepository orderCouponRepository;

  @InjectMocks
  private OrderCouponCommandServiceImpl orderCouponCommandService;

  @Captor
  private ArgumentCaptor<List<OrderCoupon>> saved;

  @Test
  void 할인_계산_결과를_쇼핑몰_쿠폰_스냅샷으로_예약_상태로_저장한다() {
    CouponQuote fixed = new CouponQuote(UUID.randomUUID(), UUID.randomUUID(), "5천원 할인",
        "3만원 이상", DiscountPolicy.fixed(5_000L, 30_000L), 5_000L);
    CouponQuote percent = new CouponQuote(UUID.randomUUID(), UUID.randomUUID(), "12.5% 할인",
        null, DiscountPolicy.percent(new BigDecimal("12.5"), 10_000L, 0L), 1_250L);
    given(orderCouponRepository.saveAll(anyList())).willAnswer(call -> call.getArgument(0));

    orderCouponCommandService.saveAppliedCoupons(1L, List.of(
        new OrderCouponCommand(10L, CouponDiscount.from(fixed)),
        new OrderCouponCommand(11L, CouponDiscount.from(percent))));

    verify(orderCouponRepository).saveAll(saved.capture());
    assertThat(saved.getValue())
        .extracting(OrderCoupon::getOrderId, OrderCoupon::getOrderShopId,
            OrderCoupon::getIssuedCouponUuid, OrderCoupon::getIssuerType,
            OrderCoupon::getDiscountPolicy, OrderCoupon::getDiscountAmount,
            OrderCoupon::getReservationStatus)
        .containsExactly(
            tuple(1L, 10L, fixed.userCouponUuid(),
                CouponIssuerType.SELLER, fixed.discountPolicy(), 5_000L,
                CouponReservationStatus.RESERVED),
            tuple(1L, 11L, percent.userCouponUuid(),
                CouponIssuerType.SELLER, percent.discountPolicy(), 1_250L,
                CouponReservationStatus.RESERVED));
  }

  @Test
  void 적용한_쿠폰이_없으면_저장하지_않는다() {
    orderCouponCommandService.saveAppliedCoupons(1L, List.of());

    verifyNoInteractions(orderCouponRepository);
  }
}
