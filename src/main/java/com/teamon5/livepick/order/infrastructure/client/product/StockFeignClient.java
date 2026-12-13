package com.teamon5.livepick.order.infrastructure.client.product;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

// product-service에 아직 없는 API다. team_requests PR-2 형식으로 요청한다.
@FeignClient(name = "product-service", contextId = "stockFeignClient")
public interface StockFeignClient {

  @PostMapping("/internal/stocks/reserve")
  ResponseEntity<Void> reserve(@RequestBody StockReserveRequest request);

  @PostMapping("/internal/stocks/release")
  ResponseEntity<Void> release(@RequestBody StockReleaseRequest request);
}
