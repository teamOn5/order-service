package com.teamon5.livepick.order.domain.model;

import static com.teamon5.livepick.order.domain.model.OrderFixtures.item;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class OrderShopTest {

  @Test
  void 쇼핑몰별_주문_금액은_상품_합계에서_할인을_빼고_배송비를_더한다() {
    OrderShop shop = OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, 3_000L, "{}", "문 앞",
        List.of(item(10_000L, 2, 1_000L), item(5_000L, 1, 0L)));

    assertThat(shop.getRegularAmount()).isEqualTo(28_000L);
    assertThat(shop.getProductAmount()).isEqualTo(25_000L);
    assertThat(shop.getDiscountAmount()).isEqualTo(1_000L);
    assertThat(shop.getPaymentAmount()).isEqualTo(27_000L);
    assertThat(shop.getDeliveryStatus()).isEqualTo(DeliveryStatus.BEFORE_PAYMENT);
  }

  @ParameterizedTest
  @MethodSource("invalidShops")
  void 쇼핑몰_정보_배송비_상품이_규칙을_어기면_예외가_발생한다(String shopName, String imageUrl,
      String deliveryRequest, long deliveryFee, List<OrderItem> items, OrderErrorCode errorCode) {
    assertThatThrownBy(() -> OrderShop.create(UUID.randomUUID(), shopName, imageUrl,
        deliveryFee, null, deliveryRequest, items))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }

  static Stream<Arguments> invalidShops() {
    List<OrderItem> items = List.of(item(1_000L, 1, 0L));
    return Stream.of(
        Arguments.of(" ", null, null, 0L, items, OrderErrorCode.INVALID_SHOP_SNAPSHOT),
        Arguments.of("가".repeat(101), null, null, 0L, items,
            OrderErrorCode.INVALID_SHOP_SNAPSHOT),
        Arguments.of("쇼핑몰", "a".repeat(1001), null, 0L, items,
            OrderErrorCode.INVALID_SHOP_SNAPSHOT),
        Arguments.of("쇼핑몰", null, "가".repeat(256), 0L, items,
            OrderErrorCode.INVALID_SHOP_SNAPSHOT),
        Arguments.of("쇼핑몰", null, null, -1L, items, OrderErrorCode.INVALID_DELIVERY_FEE),
        Arguments.of("쇼핑몰", null, null, 0L, List.of(), OrderErrorCode.EMPTY_ORDER_ITEMS),
        Arguments.of("쇼핑몰", null, null, Long.MAX_VALUE, items,
            OrderErrorCode.INVALID_ORDER_AMOUNT));
  }
}
