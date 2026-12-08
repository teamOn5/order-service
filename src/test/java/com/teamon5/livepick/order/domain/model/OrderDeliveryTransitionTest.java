package com.teamon5.livepick.order.domain.model;

import static com.teamon5.livepick.order.domain.model.OrderFixtures.NOW;
import static com.teamon5.livepick.order.domain.model.OrderFixtures.directOrder;
import static com.teamon5.livepick.order.domain.model.OrderFixtures.item;
import static com.teamon5.livepick.order.domain.model.OrderFixtures.shop;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.CancelReason;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.time.LocalDateTime;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class OrderDeliveryTransitionTest {

  private static final LocalDateTime SHIPPED = NOW.plusDays(1);
  private static final LocalDateTime DELIVERED = NOW.plusDays(2);

  @Test
  void 발송하면_송장과_발송_시각을_기록하고_다른_쇼핑몰은_그대로_둔다() {
    Order order = paidOrder();
    OrderShop target = order.getShops().get(0);

    OrderShop shipped = order.updateDelivery(target.getOrderShopUuid(),
        DeliveryStatus.IN_DELIVERY, "CJ", "1234", SHIPPED);

    assertThat(shipped).isSameAs(target);
    assertThat(shipped.getDeliveryStatus()).isEqualTo(DeliveryStatus.IN_DELIVERY);
    assertThat(shipped.getShipment()).isEqualTo(new Shipment("CJ", "1234", SHIPPED, null));
    assertThat(order.getShops().get(1).getDeliveryStatus())
        .isEqualTo(DeliveryStatus.READY_FOR_SHIPPING);
    assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
  }

  @Test
  void 배송_중에는_송장을_고칠_수_있고_발송_시각은_유지한다() {
    Order order = paidOrder();
    UUID orderShop = order.getShops().get(0).getOrderShopUuid();
    order.updateDelivery(orderShop, DeliveryStatus.IN_DELIVERY, "CJ", "1234", SHIPPED);

    OrderShop fixed = order.updateDelivery(orderShop, DeliveryStatus.IN_DELIVERY, "HANJIN",
        "5678", DELIVERED);

    assertThat(fixed.getDeliveryStatus()).isEqualTo(DeliveryStatus.IN_DELIVERY);
    assertThat(fixed.getShipment()).isEqualTo(new Shipment("HANJIN", "5678", SHIPPED, null));
  }

  @Test
  void 같은_송장으로_다시_발송하면_409() {
    Order order = paidOrder();
    UUID orderShop = order.getShops().get(0).getOrderShopUuid();
    order.updateDelivery(orderShop, DeliveryStatus.IN_DELIVERY, "CJ", "1234", SHIPPED);

    assertErrorCode(() -> order.updateDelivery(orderShop, DeliveryStatus.IN_DELIVERY, "CJ",
        "1234", DELIVERED), OrderErrorCode.DELIVERY_ALREADY_UPDATED);
  }

  @Test
  void 배송_완료하면_완료_시각을_기록하고_주문_상태는_그대로다() {
    Order order = paidOrder();
    UUID orderShop = order.getShops().get(0).getOrderShopUuid();
    order.updateDelivery(orderShop, DeliveryStatus.IN_DELIVERY, "CJ", "1234", SHIPPED);

    OrderShop delivered = order.updateDelivery(orderShop, DeliveryStatus.DELIVERED, null, null,
        DELIVERED);

    assertThat(delivered.getDeliveryStatus()).isEqualTo(DeliveryStatus.DELIVERED);
    assertThat(delivered.getShipment()).isEqualTo(new Shipment("CJ", "1234", SHIPPED, DELIVERED));
    assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    assertErrorCode(() -> order.updateDelivery(orderShop, DeliveryStatus.DELIVERED, null, null,
        DELIVERED), OrderErrorCode.DELIVERY_ALREADY_UPDATED);
    assertErrorCode(() -> order.updateDelivery(orderShop, DeliveryStatus.IN_DELIVERY, "CJ",
        "9999", DELIVERED), OrderErrorCode.INVALID_DELIVERY_STATUS_TRANSITION);
  }

  @Test
  void 발송하지_않은_주문은_배송_완료로_바꿀_수_없다() {
    Order order = paidOrder();

    assertErrorCode(() -> order.updateDelivery(order.getShops().get(0).getOrderShopUuid(),
        DeliveryStatus.DELIVERED, null, null, DELIVERED),
        OrderErrorCode.INVALID_DELIVERY_STATUS_TRANSITION);
  }

  @ParameterizedTest
  @CsvSource(value = {"NULL,1234", "' ',1234", "CJ,NULL", "CJ,' '"}, nullValues = "NULL")
  void 발송하려면_택배사와_송장번호가_필요하다(String courier, String tracking) {
    Order order = paidOrder();

    assertErrorCode(() -> order.updateDelivery(order.getShops().get(0).getOrderShopUuid(),
        DeliveryStatus.IN_DELIVERY, courier, tracking, SHIPPED),
        OrderErrorCode.INVALID_SHIPMENT_INFO);
  }

  @Test
  void 택배사_50자와_송장번호_100자를_넘으면_400() {
    Order order = paidOrder();
    UUID orderShop = order.getShops().get(0).getOrderShopUuid();

    assertErrorCode(() -> order.updateDelivery(orderShop, DeliveryStatus.IN_DELIVERY,
        "C".repeat(51), "1234", SHIPPED), OrderErrorCode.INVALID_SHIPMENT_INFO);
    assertErrorCode(() -> order.updateDelivery(orderShop, DeliveryStatus.IN_DELIVERY, "CJ",
        "1".repeat(101), SHIPPED), OrderErrorCode.INVALID_SHIPMENT_INFO);
  }

  @ParameterizedTest
  @EnumSource(value = DeliveryStatus.class, names = {"IN_DELIVERY", "DELIVERED"},
      mode = EnumSource.Mode.EXCLUDE)
  void 판매자는_발송과_배송_완료로만_바꿀_수_있다(DeliveryStatus target) {
    Order order = paidOrder();

    assertErrorCode(() -> order.updateDelivery(order.getShops().get(0).getOrderShopUuid(),
        target, "CJ", "1234", SHIPPED), OrderErrorCode.UNSUPPORTED_DELIVERY_STATUS);
  }

  @Test
  void 결제_완료가_아닌_주문은_배송을_바꿀_수_없다() {
    Order unpaid = newOrder();
    Order cancelRequested = paidOrder();
    cancelRequested.requestCancel(UUID.randomUUID(), CancelReason.BUYER_REQUEST);

    for (Order order : new Order[] {unpaid, cancelRequested}) {
      assertErrorCode(() -> order.updateDelivery(order.getShops().get(0).getOrderShopUuid(),
          DeliveryStatus.IN_DELIVERY, "CJ", "1234", SHIPPED),
          OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
    }
  }

  @Test
  void 주문에_없는_쇼핑몰_주문이면_404() {
    Order order = paidOrder();

    assertErrorCode(() -> order.updateDelivery(UUID.randomUUID(), DeliveryStatus.IN_DELIVERY,
        "CJ", "1234", SHIPPED), OrderErrorCode.ORDER_NOT_FOUND);
  }

  private Order newOrder() {
    return directOrder(shop(3_000L, item(10_000L, 1, 0L)), shop(0L, item(5_000L, 2, 0L)));
  }

  private Order paidOrder() {
    Order order = newOrder();
    order.markPaid(NOW);
    return order;
  }

  private static void assertErrorCode(ThrowingCallable callable, OrderErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
