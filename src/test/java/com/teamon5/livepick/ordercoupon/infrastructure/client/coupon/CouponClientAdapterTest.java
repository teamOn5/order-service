package com.teamon5.livepick.ordercoupon.infrastructure.client.coupon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.core.error.ErrorCode;
import com.msa.common.web.response.ApiResponse;
import com.teamon5.livepick.ordercoupon.application.client.dto.CouponQuote;
import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import com.teamon5.livepick.ordercoupon.domain.enums.DiscountType;
import com.teamon5.livepick.ordercoupon.domain.exception.OrderCouponErrorCode;
import com.teamon5.livepick.ordercoupon.domain.model.DiscountPolicy;
import feign.FeignException;
import feign.Request;
import feign.Response;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;
import org.springframework.http.ResponseEntity;

class CouponClientAdapterTest {

  private static final UUID ORDER = UUID.randomUUID();
  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID SHOP = UUID.randomUUID();
  private static final UUID FIRST = UUID.randomUUID();
  private static final UUID SECOND = UUID.randomUUID();
  private static final List<CouponReservation> COUPONS = List.of(
      new CouponReservation(FIRST, SHOP, 40_000L), new CouponReservation(SECOND, SHOP, 20_000L));

  private final CouponFeignClient feignClient = mock(CouponFeignClient.class);
  private final CouponClientAdapter adapter = new CouponClientAdapter(feignClient);

  @Test
  void 쿠폰을_한_장씩_예약한다() {
    adapter.reserve(ORDER, ACCOUNT, COUPONS);

    InOrder order = inOrder(feignClient);
    order.verify(feignClient)
        .reserve(FIRST, new CouponReserveRequest(ORDER, ACCOUNT, SHOP, 40_000L));
    order.verify(feignClient)
        .reserve(SECOND, new CouponReserveRequest(ORDER, ACCOUNT, SHOP, 20_000L));
  }

  @Test
  void 앞_쿠폰_예약이_실패하면_다음_쿠폰은_예약하지_않는다() {
    CouponReserveRequest first = new CouponReserveRequest(ORDER, ACCOUNT, SHOP, 40_000L);
    doThrow(errorStatus(409, "COUPON4094")).when(feignClient).reserve(FIRST, first);

    assertErrorCode(() -> adapter.reserve(ORDER, ACCOUNT, COUPONS),
        OrderCouponErrorCode.COUPON_ALREADY_RESERVED);
    verify(feignClient, never())
        .reserve(SECOND, new CouponReserveRequest(ORDER, ACCOUNT, SHOP, 20_000L));
  }

  @Test
  void 할인_계산_응답을_쿠폰_스냅샷으로_바꾼다() {
    UUID coupon = UUID.randomUUID();
    when(feignClient.quote(FIRST, new CouponQuoteRequest(ACCOUNT, SHOP, 40_000L)))
        .thenReturn(ResponseEntity.ok(ApiResponse.ok(new CouponQuoteResponse(coupon, "5천원 할인",
            null, DiscountType.FIXED, new BigDecimal("5000.00"), null, null,
            new BigDecimal("30000.00"), new BigDecimal("5000.00")))));

    assertThat(adapter.quote(ACCOUNT, FIRST, SHOP, 40_000L)).isEqualTo(new CouponQuote(coupon,
        FIRST, "5천원 할인", null, DiscountPolicy.fixed(5_000L, 30_000L), 5_000L));
  }

  @ParameterizedTest
  @CsvSource({"404, COUPON4042", "403, COUPON4031", "400, COUPON40017", "400, COUPON40018",
      "400, COUPON40019", "409, COUPON4093"})
  void 쓸_수_없는_쿠폰_응답은_COUPON_NOT_APPLICABLE이다(int status, String code) {
    when(feignClient.quote(FIRST, new CouponQuoteRequest(ACCOUNT, SHOP, 40_000L)))
        .thenThrow(errorStatus(status, code));

    assertErrorCode(() -> adapter.quote(ACCOUNT, FIRST, SHOP, 40_000L),
        OrderCouponErrorCode.COUPON_NOT_APPLICABLE);
  }

  @ParameterizedTest
  @CsvSource({"404, COMMON4040", "400, COMMON4000", "500, COMMON5000"})
  void 그_밖의_실패는_외부_서비스_오류로_바꾼다(int status, String code) {
    when(feignClient.quote(FIRST, new CouponQuoteRequest(ACCOUNT, SHOP, 40_000L)))
        .thenThrow(errorStatus(status, code));
    doThrow(errorStatus(status, code)).when(feignClient).release(new CouponReleaseRequest(ORDER));

    assertErrorCode(() -> adapter.quote(ACCOUNT, FIRST, SHOP, 40_000L),
        CommonErrorCode.EXTERNAL_SERVICE_ERROR);
    assertErrorCode(() -> adapter.release(ORDER), CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }

  private static void assertErrorCode(ThrowingCallable callable, ErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }

  private static FeignException errorStatus(int status, String code) {
    Request request = Request.create(Request.HttpMethod.POST, "/internal/v1/user-coupons",
        Map.of(), null, StandardCharsets.UTF_8, null);
    Response response = Response.builder()
        .status(status)
        .reason("error")
        .request(request)
        .headers(Map.of())
        .body("{\"code\":\"" + code + "\"}", StandardCharsets.UTF_8)
        .build();
    return FeignException.errorStatus("CouponFeignClient#reserve", response);
  }
}
