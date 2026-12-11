package com.teamon5.livepick.ordercoupon.application.service;

import com.teamon5.livepick.ordercoupon.application.client.CouponClient;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OrderCouponReservationServiceImpl implements OrderCouponReservationService {

  private final CouponClient couponClient;

  @Override
  public CouponDiscount quote(UUID accountUuid, UUID userCouponUuid, UUID shopUuid,
      long orderAmount) {
    return CouponDiscount.from(
        couponClient.quote(accountUuid, userCouponUuid, shopUuid, orderAmount));
  }

  @Override
  public void reserve(UUID orderUuid, UUID accountUuid, List<CouponReservation> coupons) {
    couponClient.reserve(orderUuid, accountUuid, coupons);
  }

  @Override
  public void release(UUID orderUuid) {
    couponClient.release(orderUuid);
  }
}
