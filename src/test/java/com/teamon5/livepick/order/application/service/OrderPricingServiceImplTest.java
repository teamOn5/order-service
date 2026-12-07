package com.teamon5.livepick.order.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.application.client.dto.DeliveryFeePolicy;
import com.teamon5.livepick.order.application.client.dto.ProductInfo;
import com.teamon5.livepick.order.application.client.dto.ShopInfo;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand.ItemCommand;
import com.teamon5.livepick.order.application.dto.OrderLine;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderPricingServiceImplTest {

  private static final UUID SHOP = UUID.randomUUID();
  private static final ShopInfo SHOP_INFO = new ShopInfo(SHOP, "쇼핑몰", "logo.png", true,
      new DeliveryFeePolicy(3_000L, 50_000L));

  private final OrderPricingServiceImpl pricingService = new OrderPricingServiceImpl();

  @Test
  void 쇼핑몰_상품_금액은_판매가와_수량을_곱해_더한다() {
    assertThat(pricingService.productAmount(List.of(line(49_000L, 1), line(12_000L, 2))))
        .isEqualTo(73_000L);
  }

  @Test
  void 금액이_long_범위를_넘으면_예외가_발생한다() {
    assertThatThrownBy(() -> pricingService.productAmount(List.of(line(Long.MAX_VALUE, 2))))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OrderErrorCode.INVALID_ORDER_AMOUNT);
  }

  @Test
  void 무료배송_기준_이상이면_배송비_없이_쿠폰_할인액을_상품별로_나눠_만든다() {
    OrderLine knit = line(49_000L, 1);
    OrderLine mug = line(12_000L, 1);

    OrderShop shop = pricingService.priceShop(SHOP_INFO, "문 앞", List.of(knit, mug), 5_000L);

    assertThat(shop.getShopUuid()).isEqualTo(SHOP);
    assertThat(shop.getShopName()).isEqualTo("쇼핑몰");
    assertThat(shop.getDeliveryFee()).isZero();
    assertThat(shop.getDeliveryPolicySnapshot())
        .isEqualTo("{\"baseFee\":3000,\"freeShippingThreshold\":50000}");
    assertThat(shop.getDeliveryRequest()).isEqualTo("문 앞");
    assertThat(shop.getDeliveryStatus()).isEqualTo(DeliveryStatus.BEFORE_PAYMENT);
    assertThat(shop.getProductAmount()).isEqualTo(61_000L);
    assertThat(shop.getDiscountAmount()).isEqualTo(5_000L);
    assertThat(shop.getPaymentAmount()).isEqualTo(56_000L);
    assertThat(shop.getItems())
        .extracting(OrderItem::getProductUuid, OrderItem::getSaleUnitPrice,
            OrderItem::getCouponDiscountAmount)
        .containsExactly(tuple(knit.product().productUuid(), 49_000L, 4_016L),
            tuple(mug.product().productUuid(), 12_000L, 984L));
  }

  @Test
  void 무료배송_기준은_쿠폰_적용_전_금액과_비교한다() {
    OrderShop belowThreshold = pricingService.priceShop(SHOP_INFO, null,
        List.of(line(49_999L, 1)), 0L);
    OrderShop withCoupon = pricingService.priceShop(SHOP_INFO, null,
        List.of(line(50_000L, 1)), 10_000L);

    assertThat(belowThreshold.getDeliveryFee()).isEqualTo(3_000L);
    assertThat(withCoupon.getDeliveryFee()).isZero();
    assertThat(withCoupon.getPaymentAmount()).isEqualTo(40_000L);
  }

  private static OrderLine line(long salePrice, int quantity) {
    UUID product = UUID.randomUUID();
    return new OrderLine(
        new ItemCommand(product, null, quantity, null, PurchaseSource.productPage()),
        new ProductInfo(product, null, SHOP, "상품", null, null, null, salePrice, salePrice,
            true));
  }
}
