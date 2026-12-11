package com.teamon5.livepick.ordercoupon.infrastructure.client.unavailable;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.ordercoupon.application.client.CouponClient;
import com.teamon5.livepick.ordercoupon.application.client.dto.CouponQuote;
import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

// coupon-service 예약·할인 계산 내부 API(CP-1·CP-2)가 생기면 Feign 어댑터로 바꾼다.
// 그 전까지 local이 아닌 프로필에서도 앱이 뜨도록 두고, 호출하면 502로 응답한다.
@Component
@Profile("!local")
public class UnavailableCouponClient implements CouponClient {

  @Override
  public CouponQuote quote(UUID accountUuid, UUID userCouponUuid, UUID shopUuid,
      long orderAmount) {
    throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }

  @Override
  public void reserve(UUID orderUuid, UUID accountUuid, List<CouponReservation> coupons) {
    throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }

  @Override
  public void release(UUID orderUuid) {
    throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }
}
