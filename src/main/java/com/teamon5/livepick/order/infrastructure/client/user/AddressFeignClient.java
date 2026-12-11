package com.teamon5.livepick.order.infrastructure.client.user;

import com.msa.common.web.response.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

// user-service 배송지 내부 API(US-1)다. shop-service와 달리 본문을 ApiResponse로 감싸서 내려준다.
// 배송지가 없거나 다른 회원의 배송지면 404(ADDRESS4040)로 응답한다.
@FeignClient(name = "user-profile-service", contextId = "addressFeignClient")
public interface AddressFeignClient {

  @GetMapping("/internal/users/{accountUuid}/addresses/{addressUuid}")
  ResponseEntity<ApiResponse<AddressInternalResponse>> getAddress(
      @PathVariable("accountUuid") String accountUuid,
      @PathVariable("addressUuid") String addressUuid);

  @GetMapping("/internal/users/{accountUuid}/addresses/default")
  ResponseEntity<ApiResponse<AddressInternalResponse>> getDefaultAddress(
      @PathVariable("accountUuid") String accountUuid);
}
