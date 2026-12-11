package com.teamon5.livepick.order.infrastructure.client.local;

import com.teamon5.livepick.order.application.client.ProductClient;
import com.teamon5.livepick.order.application.client.dto.ProductInfo;
import com.teamon5.livepick.order.application.client.dto.ProductOptionRef;
import java.util.List;
import java.util.UUID;
// import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

// product-service 내부 API(PR-3·PR-4)가 생기기 전까지 로컬에서 쓰는 고정 상품이다.
// 쿠폰 연동 테스트용 임시 변경: product-service·user-service 내부 API가 생기기 전까지 local 외 프로필에서도 고정값을 쓴다.
@Component
// @Profile("local")
public class LocalProductClient implements ProductClient {

  public static final UUID KNIT = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000001");
  public static final UUID KNIT_IVORY_M =
      UUID.fromString("aaaaaaaa-0000-4000-8000-000000000011");
  public static final UUID MUG = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000002");
  public static final UUID SOLD_OUT = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000003");

  private static final List<ProductInfo> PRODUCTS = List.of(
      new ProductInfo(KNIT, KNIT_IVORY_M, LocalShopClient.ACTIVE_SHOP, "울 니트", "아이보리 / M",
          null, null, 59_000L, 49_000L, true),
      new ProductInfo(MUG, null, LocalShopClient.ACTIVE_SHOP, "머그컵", null, null, null,
          12_000L, 12_000L, true),
      new ProductInfo(SOLD_OUT, null, LocalShopClient.ACTIVE_SHOP, "품절 상품", null, null, null,
          20_000L, 15_000L, false));

  @Override
  public List<ProductInfo> getProducts(List<ProductOptionRef> refs) {
    return PRODUCTS.stream().filter(product -> refs.contains(product.ref())).toList();
  }
}
