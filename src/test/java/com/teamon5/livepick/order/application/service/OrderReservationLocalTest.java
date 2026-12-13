package com.teamon5.livepick.order.application.service;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.application.client.dto.ProductOptionRef;
import com.teamon5.livepick.order.application.client.dto.StockItem;
import com.teamon5.livepick.order.infrastructure.client.local.LocalProductClient;
import com.teamon5.livepick.order.infrastructure.client.local.LocalStockClient;
import com.teamon5.livepick.ordercompensation.application.service.OrderCompensationCommandService;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponReservationServiceImpl;
import com.teamon5.livepick.ordercoupon.domain.exception.OrderCouponErrorCode;
import com.teamon5.livepick.ordercoupon.infrastructure.client.local.LocalCouponClient;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

// local 메모리 재고·쿠폰으로 쿠폰 예약 실패 시 재고가 실제로 돌아오는지 확인한다.
class OrderReservationLocalTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final List<StockItem> ALL_KNIT = List.of(new StockItem(
      new ProductOptionRef(LocalProductClient.KNIT, LocalProductClient.KNIT_IVORY_M),
      LocalStockClient.KNIT_STOCK));

  private final OrderReservationServiceImpl reservationService = new OrderReservationServiceImpl(
      new LocalStockClient(), new OrderCouponReservationServiceImpl(new LocalCouponClient()),
      mock(OrderCompensationCommandService.class));

  @Test
  void 쿠폰_예약이_실패하면_잡았던_재고가_돌아온다() {
    reservationService.reserve(UUID.randomUUID(), ACCOUNT, List.of(),
        coupons(LocalCouponClient.FIXED_5000));

    assertThatThrownBy(() -> reservationService.reserve(UUID.randomUUID(), ACCOUNT, ALL_KNIT,
        coupons(LocalCouponClient.FIXED_5000)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OrderCouponErrorCode.COUPON_ALREADY_RESERVED);

    assertThatNoException().isThrownBy(() -> reservationService.reserve(UUID.randomUUID(),
        ACCOUNT, ALL_KNIT, List.of()));
  }

  private static List<CouponReservation> coupons(UUID... userCouponUuids) {
    return Arrays.stream(userCouponUuids)
        .map(uuid -> new CouponReservation(uuid, LocalCouponClient.ACTIVE_SHOP, 50_000L))
        .toList();
  }
}
