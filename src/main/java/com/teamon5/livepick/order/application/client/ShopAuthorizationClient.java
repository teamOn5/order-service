package com.teamon5.livepick.order.application.client;

import java.util.Optional;
import java.util.UUID;

public interface ShopAuthorizationClient {

  // 쇼핑몰 관리자가 아니면 비어 있다. 호출 자체가 실패하면 COMMON5020을 던진다.
  // 역할 이름이 서비스마다 달라(OWNER/STAFF, OWNER/MEMBER) 문자열로 받는다.
  Optional<String> findShopRole(UUID shopUuid, UUID accountUuid);
}
