package com.teamon5.livepick.ordercoupon.infrastructure.client.coupon;

import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

// 예약은 coupon-service InternalUserCouponReservationController(PR #68) 형식이다.
// 해제는 coupon-service에 아직 없어 team_requests CP-1 형식으로 요청한다.
@FeignClient(name = "coupon-service", contextId = "couponFeignClient")
public interface CouponFeignClient {

  @PostMapping("/internal/v1/user-coupons/{userCouponId}/reservations")
  ResponseEntity<CouponReserveResponse> reserve(@PathVariable("userCouponId") UUID userCouponId,
      @RequestBody CouponReserveRequest request);

  @PostMapping("/internal/v1/user-coupons/reservations/release")
  ResponseEntity<Void> release(@RequestBody CouponReleaseRequest request);
}
