package com.teamon5.livepick.ordercoupon.infrastructure.client.coupon;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.web.response.ApiResponse;
import com.teamon5.livepick.ordercoupon.application.client.CouponClient;
import com.teamon5.livepick.ordercoupon.application.client.dto.CouponQuote;
import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import com.teamon5.livepick.ordercoupon.domain.exception.OrderCouponErrorCode;
import feign.FeignException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!local")
@RequiredArgsConstructor
public class CouponClientAdapter implements CouponClient {

  private static final String RESERVED_BY_OTHER_ORDER = "COUPON4094";
  // 없음, 주인 아님, 다른 쇼핑몰, 만료, 최소 주문금액 미달, 이미 사용
  private static final List<String> NOT_APPLICABLE = List.of("COUPON4042", "COUPON4031",
      "COUPON40017", "COUPON40018", "COUPON40019", "COUPON4093");

  private final CouponFeignClient couponFeignClient;

  @Override
  public CouponQuote quote(UUID accountUuid, UUID userCouponUuid, UUID shopUuid,
      long orderAmount) {
    ApiResponse<CouponQuoteResponse> response;
    try {
      response = couponFeignClient.quote(userCouponUuid,
          new CouponQuoteRequest(accountUuid, shopUuid, orderAmount)).getBody();
    } catch (FeignException e) {
      throw translate(e);
    }
    if (response == null || response.data() == null) {
      throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
    }
    return response.data().toQuote(userCouponUuid);
  }

  // coupon-service는 쿠폰 하나씩 예약한다. 중간에 실패하면 호출한 쪽이 주문의 예약을 해제한다.
  @Override
  public void reserve(UUID orderUuid, UUID accountUuid, List<CouponReservation> coupons) {
    for (CouponReservation coupon : coupons) {
      try {
        couponFeignClient.reserve(coupon.userCouponUuid(), new CouponReserveRequest(orderUuid,
            accountUuid, coupon.shopUuid(), coupon.orderAmount()));
      } catch (FeignException e) {
        throw translate(e);
      }
    }
  }

  @Override
  public void release(UUID orderUuid) {
    try {
      couponFeignClient.release(new CouponReleaseRequest(orderUuid));
    } catch (FeignException e) {
      throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR, e);
    }
  }

  // HTTP 상태만 보면 없는 API의 404를 없는 쿠폰으로 오해하므로 에러 코드로 구분한다.
  private static BusinessException translate(FeignException e) {
    String body = e.contentUTF8();
    if (hasCode(body, RESERVED_BY_OTHER_ORDER)) {
      return new BusinessException(OrderCouponErrorCode.COUPON_ALREADY_RESERVED, e);
    }
    if (NOT_APPLICABLE.stream().anyMatch(code -> hasCode(body, code))) {
      return new BusinessException(OrderCouponErrorCode.COUPON_NOT_APPLICABLE, e);
    }
    return new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR, e);
  }

  private static boolean hasCode(String body, String code) {
    return body.contains("\"" + code + "\"");
  }
}
