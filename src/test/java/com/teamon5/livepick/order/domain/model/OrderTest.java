package com.teamon5.livepick.order.domain.model;

import static com.teamon5.livepick.order.domain.model.OrderFixtures.ACCOUNT_UUID;
import static com.teamon5.livepick.order.domain.model.OrderFixtures.NOW;
import static com.teamon5.livepick.order.domain.model.OrderFixtures.RECEIVER;
import static com.teamon5.livepick.order.domain.model.OrderFixtures.directOrder;
import static com.teamon5.livepick.order.domain.model.OrderFixtures.item;
import static com.teamon5.livepick.order.domain.model.OrderFixtures.shop;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class OrderTest {

  @Test
  void 주문_금액은_쇼핑몰별_금액의_합이고_최종_결제액_불변식을_지킨다() {
    Order order = directOrder(
        shop(3_000L, item(10_000L, 2, 1_000L)),
        shop(0L, item(5_000L, 1, 500L), item(2_000L, 3, 0L)));

    assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
    assertThat(order.getTotalRegularAmount()).isEqualTo(37_000L);
    assertThat(order.getTotalProductAmount()).isEqualTo(31_000L);
    assertThat(order.getTotalDiscountAmount()).isEqualTo(1_500L);
    assertThat(order.getFinalPaymentAmount()).isEqualTo(32_500L)
        .isEqualTo(order.getTotalProductAmount() - order.getTotalDiscountAmount()
            + order.getTotalDeliveryFee());
    assertThat(order.getTotalRefundedAmount()).isZero();
  }

  @Test
  void 저장_전_주문은_같은_주문_UUID와_내용으로_주문번호만_바꿀_수_있다() {
    Order order = directOrder(shop(3_000L, item(10_000L, 1, 0L)));

    Order renumbered = order.renumber("ORD2");

    assertThat(renumbered.getOrderNumber()).isEqualTo("ORD2");
    assertThat(renumbered).usingRecursiveComparison().ignoringFields("orderNumber")
        .isEqualTo(order);
  }

  @Test
  void 저장된_주문은_주문번호를_바꿀_수_없다() {
    Order saved = Order.restore(1L, UUID.randomUUID(), "ORD1", ACCOUNT_UUID, "idem",
        OrderSource.DIRECT, OrderStatus.CREATED, null, null, null, 0L, null, RECEIVER,
        List.of(shop(0L, item(1_000L, 1, 0L))), NOW, null, null, 0L);

    assertThatThrownBy(() -> saved.renumber("ORD2")).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void 장바구니_주문은_모든_상품에_장바구니_항목이_있어야_한다() {
    Order order = Order.create(ACCOUNT_UUID, "idem", "ORD1", OrderSource.CART, null, RECEIVER,
        List.of(shop(0L, item(1_000L, 1, 0L, UUID.randomUUID()))), NOW);

    assertThat(order.getOrderSource()).isEqualTo(OrderSource.CART);
  }

  @ParameterizedTest
  @MethodSource("cartMismatches")
  void 주문_경로와_장바구니_항목이_맞지_않으면_예외가_발생한다(OrderSource source,
      UUID cartItemUuid) {
    assertErrorCode(() -> Order.create(ACCOUNT_UUID, "idem", "ORD1", source, null, RECEIVER,
        List.of(shop(0L, item(1_000L, 1, 0L, cartItemUuid))), NOW),
        OrderErrorCode.INVALID_CART_ITEM);
  }

  @Test
  void 같은_쇼핑몰이_두_번_들어가면_예외가_발생한다() {
    UUID shopUuid = UUID.randomUUID();
    OrderShop first = OrderShop.create(shopUuid, "쇼핑몰", null, 0L, null, null,
        List.of(item(1_000L, 1, 0L)));
    OrderShop second = OrderShop.create(shopUuid, "쇼핑몰", null, 0L, null, null,
        List.of(item(2_000L, 1, 0L)));

    assertErrorCode(() -> directOrder(first, second), OrderErrorCode.DUPLICATE_ORDER_SHOP);
  }

  @ParameterizedTest
  @MethodSource("invalidRequests")
  void 주문_요청_정보가_규칙을_어기면_예외가_발생한다(String idempotencyKey, String ordererName,
      List<OrderShop> shops, OrderErrorCode errorCode) {
    assertErrorCode(() -> Order.create(ACCOUNT_UUID, idempotencyKey, "ORD1",
        OrderSource.DIRECT, ordererName, RECEIVER, shops, NOW), errorCode);
  }

  @Test
  void 수령인_정보가_규칙을_어기면_예외가_발생한다() {
    assertErrorCode(() -> new Receiver(" ", "010", "06236", "주소", null, null, null),
        OrderErrorCode.INVALID_ORDERER_INFO);
    assertErrorCode(() -> new Receiver("이름", "0".repeat(21), "06236", "주소", null, null, null),
        OrderErrorCode.INVALID_ORDERER_INFO);
    assertErrorCode(() -> new Receiver("이름", "010", "06236", "주소", null, "가".repeat(21),
        null), OrderErrorCode.INVALID_ORDERER_INFO);
  }

  static Stream<Arguments> cartMismatches() {
    return Stream.of(
        Arguments.of(OrderSource.CART, null),
        Arguments.of(OrderSource.DIRECT, UUID.randomUUID()));
  }

  static Stream<Arguments> invalidRequests() {
    List<OrderShop> shops = List.of(shop(0L, item(1_000L, 1, 0L)));
    return Stream.of(
        Arguments.of(" ", null, shops, OrderErrorCode.INVALID_IDEMPOTENCY_KEY),
        Arguments.of("k".repeat(101), null, shops, OrderErrorCode.INVALID_IDEMPOTENCY_KEY),
        Arguments.of("idem", "가".repeat(51), shops, OrderErrorCode.INVALID_ORDERER_INFO),
        Arguments.of("idem", null, List.of(), OrderErrorCode.EMPTY_ORDER_ITEMS));
  }

  private void assertErrorCode(ThrowingCallable callable, OrderErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
