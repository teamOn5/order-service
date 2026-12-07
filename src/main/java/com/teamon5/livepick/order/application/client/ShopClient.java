package com.teamon5.livepick.order.application.client;

import com.teamon5.livepick.order.application.client.dto.ShopInfo;
import java.util.Optional;
import java.util.UUID;

public interface ShopClient {

  // 없는 쇼핑몰이면 비어 있다. 호출 자체가 실패하면 COMMON5020을 던진다.
  Optional<ShopInfo> findShop(UUID shopUuid);
}
