package com.teamon5.livepick.ordercompensation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.service.OrderReservationService;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationAction;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationStatus;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationTarget;
import com.teamon5.livepick.ordercompensation.domain.model.OrderCompensation;
import com.teamon5.livepick.ordercompensation.domain.repository.OrderCompensationRepository;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponReservationService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderCompensationRetryServiceImplTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 10, 0);
  private static final LocalDateTime LEASE_UNTIL = NOW.plusMinutes(1);

  @Mock
  private OrderCompensationRepository repository;

  @Mock
  private OrderReservationService orderReservationService;

  @Mock
  private OrderCouponReservationService couponService;

  @InjectMocks
  private OrderCompensationRetryServiceImpl retryService;

  @Test
  void 선점한_재고_보상은_재고를_해제하고_완료로_저장한다() {
    OrderCompensation stock = due(CompensationTarget.PRODUCT_STOCK, 0);
    givenDue(stock);

    int processed = retryService.retryDue(NOW, 50);

    assertThat(processed).isEqualTo(1);
    verify(orderReservationService).releaseStock(stock.getOrderUuid());
    verifyNoInteractions(couponService);
    verify(repository).save(stock);
    assertThat(stock.getStatus()).isEqualTo(CompensationStatus.SUCCEEDED);
    assertThat(stock.getNextRetryAt()).isNull();
  }

  @Test
  void 쿠폰_보상은_쿠폰을_해제한다() {
    OrderCompensation coupon = due(CompensationTarget.COUPON, 0);
    givenDue(coupon);

    retryService.retryDue(NOW, 50);

    verify(couponService).release(coupon.getOrderUuid());
    verify(orderReservationService, never()).releaseStock(any());
  }

  @Test
  void 해제에_실패하면_백오프_뒤로_다음_시도를_미룬다() {
    OrderCompensation stock = due(CompensationTarget.PRODUCT_STOCK, 0);
    givenDue(stock);
    willThrow(new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR))
        .given(orderReservationService).releaseStock(stock.getOrderUuid());

    retryService.retryDue(NOW, 50);

    verify(repository).save(stock);
    assertThat(stock.getStatus()).isEqualTo(CompensationStatus.PENDING);
    assertThat(stock.getRetryCount()).isEqualTo(1);
    assertThat(stock.getNextRetryAt()).isEqualTo(NOW.plusSeconds(10));
    assertThat(stock.getLastError()).isNotBlank();
  }

  @Test
  void 열_번째_실패면_더_시도하지_않고_GAVE_UP으로_남긴다() {
    OrderCompensation coupon = due(CompensationTarget.COUPON, 9);
    givenDue(coupon);
    willThrow(new IllegalStateException("timeout")).given(couponService)
        .release(coupon.getOrderUuid());

    retryService.retryDue(NOW, 50);

    assertThat(coupon.getStatus()).isEqualTo(CompensationStatus.GAVE_UP);
    assertThat(coupon.getRetryCount()).isEqualTo(10);
    assertThat(coupon.getNextRetryAt()).isNull();
    verify(repository).save(coupon);
  }

  @Test
  void 다른_인스턴스가_먼저_선점한_건은_건너뛴다() {
    OrderCompensation stock = due(CompensationTarget.PRODUCT_STOCK, 0);
    given(repository.findDue(NOW, 50)).willReturn(List.of(stock));
    given(repository.claim(stock.getCompensationUuid(), NOW, LEASE_UNTIL)).willReturn(false);

    assertThat(retryService.retryDue(NOW, 50)).isZero();

    verifyNoInteractions(orderReservationService, couponService);
    verify(repository, never()).save(any());
  }

  @Test
  void 한_건이_실패해도_나머지_건을_계속_처리한다() {
    OrderCompensation failing = due(CompensationTarget.PRODUCT_STOCK, 0);
    OrderCompensation next = due(CompensationTarget.COUPON, 0);
    givenDue(failing, next);
    willThrow(new IllegalStateException("down")).given(orderReservationService)
        .releaseStock(failing.getOrderUuid());

    assertThat(retryService.retryDue(NOW, 50)).isEqualTo(2);

    assertThat(next.getStatus()).isEqualTo(CompensationStatus.SUCCEEDED);
  }

  private void givenDue(OrderCompensation... compensations) {
    given(repository.findDue(NOW, 50)).willReturn(List.of(compensations));
    for (OrderCompensation compensation : compensations) {
      given(repository.claim(compensation.getCompensationUuid(), NOW, LEASE_UNTIL))
          .willReturn(true);
    }
  }

  private static OrderCompensation due(CompensationTarget target, int retryCount) {
    UUID order = UUID.randomUUID();
    return OrderCompensation.restore(1L, UUID.randomUUID(), order, target,
        CompensationAction.RELEASE, "{\"orderUuid\":\"" + order + "\"}",
        CompensationStatus.PENDING, retryCount, NOW.minusSeconds(1), null);
  }
}
