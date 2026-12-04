package com.teamon5.livepick.order.infrastructure.client.shop;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

// 현재 shop-service 구현을 따른다: /api/v1/internal 경로, ApiResponse로 감싸지 않은 응답.
@FeignClient(name = "shop-service", contextId = "shopFeignClient")
public interface ShopFeignClient {

  @GetMapping("/api/v1/internal/shops/{shopUuid}")
  ShopInternalResponse getShop(@PathVariable("shopUuid") String shopUuid);
}
