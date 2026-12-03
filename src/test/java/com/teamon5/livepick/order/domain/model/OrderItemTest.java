package com.teamon5.livepick.order.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.util.UUID;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class OrderItemTest {

  private static final UUID PRODUCT_UUID = UUID.randomUUID();
  private static final ProductSnapshot PRODUCT =
      new ProductSnapshot("무선 이어폰", "화이트", "노이즈 캔슬링", "https://img.example/1.png");

  @Test
  void 주문_상품을_만들면_금액이_계산되고_주문_상태로_시작한다() {
    OrderItem item = OrderItem.create(PRODUCT_UUID, null, null, PurchaseSource.productPage(),
        PRODUCT, 12_000L, 10_000L, 3, 2_000L);

    assertThat(item.getId()).isNull();
    assertThat(item.getOrderItemUuid()).isNotNull();
    assertThat(item.getRegularAmount()).isEqualTo(36_000L);
    assertThat(item.getLineAmount()).isEqualTo(30_000L);
    assertThat(item.getCouponDiscountAmount()).isEqualTo(2_000L);
    assertThat(item.getStatus()).isEqualTo(OrderItemStatus.ORDERED);
  }

  @Test
  void 쿠폰_할인액이_상품_주문_금액과_같아도_만들_수_있다() {
    OrderItem item = OrderItem.create(PRODUCT_UUID, null, null, PurchaseSource.productPage(),
        PRODUCT, 10_000L, 10_000L, 1, 10_000L);

    assertThat(item.getCouponDiscountAmount()).isEqualTo(item.getLineAmount());
  }

  @ParameterizedTest
  @MethodSource("invalidItems")
  void 가격_수량_할인이_규칙을_어기면_예외가_발생한다(long regular, long sale, int quantity,
      long discount, OrderErrorCode errorCode) {
    assertErrorCode(() -> OrderItem.create(PRODUCT_UUID, null, null,
        PurchaseSource.productPage(), PRODUCT, regular, sale, quantity, discount), errorCode);
  }

  @ParameterizedTest
  @MethodSource("invalidSnapshots")
  void 상품_스냅샷이_길이_규칙을_어기면_예외가_발생한다(String name, String optionName,
      String summary, String imageUrl) {
    assertErrorCode(() -> new ProductSnapshot(name, optionName, summary, imageUrl),
        OrderErrorCode.INVALID_PRODUCT_SNAPSHOT);
  }

  static Stream<Arguments> invalidItems() {
    return Stream.of(
        Arguments.of(10_000L, -1L, 1, 0L, OrderErrorCode.INVALID_ORDER_ITEM_PRICE),
        Arguments.of(9_000L, 10_000L, 1, 0L, OrderErrorCode.INVALID_ORDER_ITEM_PRICE),
        Arguments.of(Long.MAX_VALUE, 10_000L, 2, 0L, OrderErrorCode.INVALID_ORDER_ITEM_PRICE),
        Arguments.of(10_000L, 10_000L, 0, 0L, OrderErrorCode.INVALID_ORDER_ITEM_QUANTITY),
        Arguments.of(10_000L, 10_000L, 1, -1L, OrderErrorCode.INVALID_COUPON_DISCOUNT),
        Arguments.of(10_000L, 10_000L, 1, 10_001L, OrderErrorCode.INVALID_COUPON_DISCOUNT));
  }

  static Stream<Arguments> invalidSnapshots() {
    return Stream.of(
        Arguments.of(null, null, null, null),
        Arguments.of(" ", null, null, null),
        Arguments.of("가".repeat(201), null, null, null),
        Arguments.of("상품", "가".repeat(201), null, null),
        Arguments.of("상품", null, "가".repeat(256), null),
        Arguments.of("상품", null, null, "a".repeat(1001)));
  }

  private void assertErrorCode(ThrowingCallable callable, OrderErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
