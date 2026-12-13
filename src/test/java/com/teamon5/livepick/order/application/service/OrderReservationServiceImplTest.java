package com.teamon5.livepick.order.application.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.core.error.ErrorCode;
import com.teamon5.livepick.order.application.client.StockClient;
import com.teamon5.livepick.order.application.client.dto.ProductOptionRef;
import com.teamon5.livepick.order.application.client.dto.StockItem;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.ordercompensation.application.service.OrderCompensationCommandService;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponReservationService;
import com.teamon5.livepick.ordercoupon.domain.exception.OrderCouponErrorCode;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderReservationServiceImplTest {

  private static final UUID ORDER = UUID.randomUUID();
  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final List<StockItem> STOCK =
      List.of(new StockItem(new ProductOptionRef(UUID.randomUUID(), null), 1));
  private static final List<CouponReservation> COUPONS = List.of(coupon());

  @Mock
  private StockClient stockClient;

  @Mock
  private OrderCouponReservationService couponService;

  @Mock
  private OrderCompensationCommandService compensationService;

  @InjectMocks
  private OrderReservationServiceImpl reservationService;

  @Test
  void 재고를_먼저_잡고_쿠폰을_잡는다() {
    reservationService.reserve(ORDER, ACCOUNT, STOCK, COUPONS);

    InOrder order = inOrder(stockClient, couponService);
    order.verify(stockClient).reserve(ORDER, STOCK);
    order.verify(couponService).reserve(ORDER, ACCOUNT, COUPONS);
    verify(stockClient, never()).release(any());
  }

  @Test
  void 쿠폰이_없으면_쿠폰은_호출하지_않는다() {
    reservationService.reserve(ORDER, ACCOUNT, STOCK, List.of());

    verify(stockClient).reserve(ORDER, STOCK);
    verifyNoInteractions(couponService);
  }

  @Test
  void 재고를_못_잡으면_쿠폰을_호출하지_않고_되돌릴_것도_없다() {
    willThrow(new BusinessException(OrderErrorCode.OUT_OF_STOCK))
        .given(stockClient).reserve(ORDER, STOCK);

    assertErrorCode(() -> reservationService.reserve(ORDER, ACCOUNT, STOCK, COUPONS),
        OrderErrorCode.OUT_OF_STOCK);

    verify(stockClient, never()).release(any());
    verifyNoInteractions(couponService, compensationService);
  }

  @Test
  void 쿠폰을_못_잡으면_잡은_재고를_되돌리고_쿠폰_오류를_그대로_던진다() {
    willThrow(new BusinessException(OrderCouponErrorCode.COUPON_ALREADY_RESERVED))
        .given(couponService).reserve(ORDER, ACCOUNT, COUPONS);

    assertErrorCode(() -> reservationService.reserve(ORDER, ACCOUNT, STOCK, COUPONS),
        OrderCouponErrorCode.COUPON_ALREADY_RESERVED);

    verify(stockClient).release(ORDER);
    verify(couponService, never()).release(any());
    verifyNoInteractions(compensationService);
  }

  @Test
  void 쿠폰_여러_장_중_일부만_잡혔을_수_있으면_쿠폰도_되돌린다() {
    List<CouponReservation> coupons = List.of(coupon(), coupon());
    willThrow(new BusinessException(OrderCouponErrorCode.COUPON_ALREADY_RESERVED))
        .given(couponService).reserve(ORDER, ACCOUNT, coupons);
    willThrow(new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR))
        .given(couponService).release(ORDER);

    assertErrorCode(() -> reservationService.reserve(ORDER, ACCOUNT, STOCK, coupons),
        OrderCouponErrorCode.COUPON_ALREADY_RESERVED);

    verify(stockClient).release(ORDER);
    verify(compensationService).recordCouponReleaseFailure(ORDER);
  }

  @Test
  void 재고를_되돌리지_못하면_보상_대상으로_기록하고_쿠폰_오류를_던진다() {
    willThrow(new BusinessException(OrderCouponErrorCode.COUPON_NOT_APPLICABLE))
        .given(couponService).reserve(ORDER, ACCOUNT, COUPONS);
    willThrow(new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR))
        .given(stockClient).release(ORDER);

    assertErrorCode(() -> reservationService.reserve(ORDER, ACCOUNT, STOCK, COUPONS),
        OrderCouponErrorCode.COUPON_NOT_APPLICABLE);

    verify(compensationService).recordStockReleaseFailure(ORDER);
  }

  @Test
  void 보상_기록까지_실패해도_원래_오류를_던진다() {
    willThrow(new BusinessException(OrderCouponErrorCode.COUPON_NOT_APPLICABLE))
        .given(couponService).reserve(ORDER, ACCOUNT, COUPONS);
    willThrow(new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR))
        .given(stockClient).release(ORDER);
    willThrow(new IllegalStateException("DB 오류"))
        .given(compensationService).recordStockReleaseFailure(ORDER);

    assertErrorCode(() -> reservationService.reserve(ORDER, ACCOUNT, STOCK, COUPONS),
        OrderCouponErrorCode.COUPON_NOT_APPLICABLE);
  }

  @Test
  void 모두_되돌릴_때_하나가_실패해도_나머지는_되돌리고_실패한_것만_기록한다() {
    willThrow(new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR))
        .given(stockClient).release(ORDER);

    assertThatCode(() -> reservationService.releaseAll(ORDER, true)).doesNotThrowAnyException();

    verify(couponService).release(ORDER);
    verify(compensationService).recordStockReleaseFailure(ORDER);
    verify(compensationService, never()).recordCouponReleaseFailure(any());
  }

  @Test
  void 보상_재시도용_재고_해제는_실패를_기록하지_않고_그대로_던진다() {
    willThrow(new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR))
        .given(stockClient).release(ORDER);

    assertErrorCode(() -> reservationService.releaseStock(ORDER),
        CommonErrorCode.EXTERNAL_SERVICE_ERROR);
    verifyNoInteractions(compensationService, couponService);
  }

  @Test
  void 쿠폰을_잡지_않았으면_재고만_되돌린다() {
    reservationService.releaseAll(ORDER, false);

    verify(stockClient).release(ORDER);
    verifyNoInteractions(couponService, compensationService);
  }

  private static CouponReservation coupon() {
    return new CouponReservation(UUID.randomUUID(), UUID.randomUUID(), 50_000L);
  }

  private static void assertErrorCode(ThrowingCallable callable, ErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
