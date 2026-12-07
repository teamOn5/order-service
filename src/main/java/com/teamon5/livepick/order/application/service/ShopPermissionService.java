package com.teamon5.livepick.order.application.service;

import java.util.UUID;

public interface ShopPermissionService {

  // 로그인하지 않았으면 401, 쇼핑몰 관리자가 아니면 403을 던진다.
  void validateShopAdmin(UUID accountUuid, UUID shopUuid);
}
