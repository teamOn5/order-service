package com.teamon5.livepick.order.infrastructure.client.local;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.order.application.client.dto.DeliveryFeePolicy;
import com.teamon5.livepick.order.application.client.dto.ProductInfo;
import com.teamon5.livepick.order.application.client.dto.ProductOptionRef;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LocalClientsTest {

  @Test
  void 로컬_쇼핑몰은_영업_중과_휴업_두_곳만_있다() {
    LocalShopClient client = new LocalShopClient();

    assertThat(client.findShop(LocalShopClient.ACTIVE_SHOP)).hasValueSatisfying(shop -> {
      assertThat(shop.orderable()).isTrue();
      assertThat(shop.deliveryFeePolicy()).isEqualTo(new DeliveryFeePolicy(3_000L, 50_000L));
    });
    assertThat(client.findShop(LocalShopClient.CLOSED_SHOP))
        .hasValueSatisfying(shop -> assertThat(shop.orderable()).isFalse());
    assertThat(client.findShop(UUID.randomUUID())).isEmpty();
  }

  @Test
  void 로컬_상품은_상품과_옵션이_모두_맞을_때만_돌려준다() {
    LocalProductClient client = new LocalProductClient();

    List<ProductInfo> products = client.getProducts(List.of(
        new ProductOptionRef(LocalProductClient.KNIT, LocalProductClient.KNIT_IVORY_M),
        new ProductOptionRef(LocalProductClient.MUG, null),
        new ProductOptionRef(LocalProductClient.KNIT, UUID.randomUUID()),
        new ProductOptionRef(UUID.randomUUID(), null)));

    assertThat(products).extracting(ProductInfo::productUuid)
        .containsExactlyInAnyOrder(LocalProductClient.KNIT, LocalProductClient.MUG);
    assertThat(products).allSatisfy(product -> {
      assertThat(product.shopUuid()).isEqualTo(LocalShopClient.ACTIVE_SHOP);
      assertThat(product.salePrice()).isLessThanOrEqualTo(product.regularPrice());
    });
    assertThat(client.getProducts(List.of(
        new ProductOptionRef(LocalProductClient.SOLD_OUT, null))))
        .singleElement()
        .satisfies(product -> assertThat(product.orderable()).isFalse());
  }

  @Test
  void 로컬_배송지는_기본_배송지_하나만_있다() {
    LocalAddressClient client = new LocalAddressClient();
    UUID account = UUID.randomUUID();

    assertThat(client.findDefaultAddress(account))
        .hasValueSatisfying(address -> assertThat(address.addressUuid())
            .isEqualTo(LocalAddressClient.HOME));
    assertThat(client.findAddress(account, LocalAddressClient.HOME)).isPresent();
    assertThat(client.findAddress(account, UUID.randomUUID())).isEmpty();
  }
}
