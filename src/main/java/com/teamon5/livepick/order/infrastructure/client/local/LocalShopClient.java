package com.teamon5.livepick.order.infrastructure.client.local;

import com.teamon5.livepick.order.application.client.ShopClient;
import com.teamon5.livepick.order.application.client.dto.DeliveryFeePolicy;
import com.teamon5.livepick.order.application.client.dto.ShopInfo;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
// import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

// shop-service 없이 로컬에서 주문 흐름을 확인하기 위한 고정 응답이다.
// 쿠폰 연동 테스트용 임시 변경: shop-service 대신 local 외 프로필에서도 고정값을 쓴다.
// order.local-product.shop-uuid로 지정한 쇼핑몰(실제 쿠폰의 쇼핑몰)도 영업 중인 쇼핑몰로 본다.
@Component
// @Profile("local")
public class LocalShopClient implements ShopClient {

  public static final UUID ACTIVE_SHOP = UUID.fromString("22222222-2222-4222-8222-222222222222");
  public static final UUID CLOSED_SHOP = UUID.fromString("33333333-3333-4333-8333-333333333333");

  private final Map<UUID, ShopInfo> shops = new HashMap<>();

  public LocalShopClient() {
    this(ACTIVE_SHOP);
  }

  @Autowired
  public LocalShopClient(
      @Value("${order.local-product.shop-uuid:22222222-2222-4222-8222-222222222222}")
      UUID testShopUuid) {
    shops.put(testShopUuid, new ShopInfo(testShopUuid, "테스트 쇼핑몰", null, true,
        new DeliveryFeePolicy(3_000L, 50_000L)));
    shops.put(ACTIVE_SHOP, new ShopInfo(ACTIVE_SHOP, "로컬 쇼핑몰", null, true,
        new DeliveryFeePolicy(3_000L, 50_000L)));
    shops.put(CLOSED_SHOP, new ShopInfo(CLOSED_SHOP, "휴업 쇼핑몰", null, false,
        new DeliveryFeePolicy(2_500L, null)));
  }

  @Override
  public Optional<ShopInfo> findShop(UUID shopUuid) {
    return Optional.ofNullable(shops.get(shopUuid));
  }
}
