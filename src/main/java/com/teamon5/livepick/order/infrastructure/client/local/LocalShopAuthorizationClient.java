package com.teamon5.livepick.order.infrastructure.client.local;

import com.teamon5.livepick.order.application.client.ShopAuthorizationClient;
import java.util.Optional;
import java.util.UUID;
// import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

// shop-service 없이 로컬에서 판매자 API를 확인하기 위해 항상 OWNER로 응답한다.
// 쿠폰 연동 테스트용 임시 변경: shop-service 대신 local 외 프로필에서도 고정값을 쓴다.
@Component
// @Profile("local")
public class LocalShopAuthorizationClient implements ShopAuthorizationClient {

  private static final String OWNER = "OWNER";

  @Override
  public Optional<String> findShopRole(UUID shopUuid, UUID accountUuid) {
    return Optional.of(OWNER);
  }
}
