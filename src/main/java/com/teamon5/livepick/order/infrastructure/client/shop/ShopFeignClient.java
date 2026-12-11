package com.teamon5.livepick.order.infrastructure.client.shop;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

// 현재 shop-service 구현을 따른다: /api/v1/internal 경로.
@FeignClient(name = "shop-service", contextId = "shopFeignClient")
public interface ShopFeignClient {

  @GetMapping("/api/v1/internal/shops/{shopUuid}")
  ResponseEntity<ShopInternalResponse> getShop(@PathVariable("shopUuid") String shopUuid);

  // live-service와 같은 계약이다. shop-service에 아직 없다(team_requests SH-5).
  @GetMapping("/api/v1/internal/shops/{shopUuid}/admins/{accountUuid}/permissions")
  ResponseEntity<ShopPermissionResponse> getAdminPermission(
      @PathVariable("shopUuid") String shopUuid, @PathVariable("accountUuid") String accountUuid);
}
