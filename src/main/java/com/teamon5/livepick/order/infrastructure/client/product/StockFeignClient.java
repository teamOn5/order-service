package com.teamon5.livepick.order.infrastructure.client.product;

import com.msa.common.web.response.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

// product-service에 아직 없는 API다. team_requests PR-2 형식으로 요청한다.
@FeignClient(name = "product-service", contextId = "stockFeignClient")
public interface StockFeignClient {

  @PostMapping("/internal/stocks/reserve")
  ResponseEntity<ApiResponse<Void>> reserve(@RequestBody StockReserveRequest request);

  @PostMapping("/internal/stocks/release")
  ResponseEntity<ApiResponse<Void>> release(@RequestBody StockReleaseRequest request);
}
