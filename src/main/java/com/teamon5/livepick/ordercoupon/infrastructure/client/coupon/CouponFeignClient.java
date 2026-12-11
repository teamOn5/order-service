package com.teamon5.livepick.ordercoupon.infrastructure.client.coupon;

import com.msa.common.web.response.ApiResponse;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

// 예약은 coupon-service PR #65 형식이다.
// 할인 계산과 해제는 coupon-service에 아직 없어 team_requests CP-1·CP-2 형식으로 요청한다.
@FeignClient(name = "coupon-service", contextId = "couponFeignClient")
public interface CouponFeignClient {

  @PostMapping("/internal/v1/user-coupons/{userCouponId}/quote")
  ResponseEntity<ApiResponse<CouponQuoteResponse>> quote(
      @PathVariable("userCouponId") UUID userCouponId, @RequestBody CouponQuoteRequest request);

  @PostMapping("/internal/v1/user-coupons/{userCouponId}/reservations")
  ResponseEntity<ApiResponse<Void>> reserve(@PathVariable("userCouponId") UUID userCouponId,
      @RequestBody CouponReserveRequest request);

  @PostMapping("/internal/v1/user-coupons/reservations/release")
  ResponseEntity<ApiResponse<Void>> release(@RequestBody CouponReleaseRequest request);
}
