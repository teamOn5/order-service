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
import com.teamon5.livepick.order.domain.enums.CancelReason;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class OrderStatusTransitionTest {

  private static final LocalDateTime LATER = NOW.plusMinutes(5);
  private static final UUID CANCEL_REQUEST = UUID.randomUUID();
  private static final CancelReason BUYER = CancelReason.BUYER_REQUEST;

  @Test
  void 결제_승인되면_결제_완료로_바뀌고_배송_준비_상태가_된다() {
    Order order = newOrder();

    order.markPaid(LATER);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    assertThat(order.getPaidAt()).isEqualTo(LATER);
    assertThat(order.wasPaid()).isTrue();
    assertState(order, OrderItemStatus.PAID, DeliveryStatus.READY_FOR_SHIPPING);
  }

  @Test
  void 이미_결제된_주문은_다시_결제_완료로_바꿀_수_없다() {
    Order order = newOrder();
    order.markPaid(LATER);

    assertErrorCode(() -> order.markPaid(LATER), OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
  }

  @Test
  void 취소를_요청하면_직전_상태와_요청_키와_사유를_기록하고_자원은_그대로_둔다() {
    Order order = paidOrder();

    order.requestCancel(CANCEL_REQUEST, CancelReason.SELLER_REQUEST);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCEL_REQUESTED);
    assertThat(order.getStatusBeforeCancel()).isEqualTo(OrderStatus.PAID);
    assertThat(order.getCancelRequestUuid()).isEqualTo(CANCEL_REQUEST);
    assertThat(order.getCancelReason()).isEqualTo(CancelReason.SELLER_REQUEST);
    assertState(order, OrderItemStatus.CANCEL_REQUESTED, DeliveryStatus.READY_FOR_SHIPPING);
  }

  @Test
  void 취소_요청_중인_주문은_다시_취소를_요청할_수_없다() {
    Order order = newOrder();
    order.requestCancel(CANCEL_REQUEST, BUYER);

    assertErrorCode(() -> order.requestCancel(UUID.randomUUID(), BUYER),
        OrderErrorCode.CANCEL_ALREADY_REQUESTED);
  }

  @Test
  void 취소된_주문은_취소를_요청할_수_없다() {
    Order order = newOrder();
    order.cancelUnpaid(LATER);

    assertErrorCode(() -> order.requestCancel(UUID.randomUUID(), BUYER),
        OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
  }

  @ParameterizedTest
  @EnumSource(value = DeliveryStatus.class,
      names = {"IN_DELIVERY", "DELIVERED", "RETURN_REQUESTED", "RETURNED"})
  void 배송이_시작된_쇼핑몰_주문이_있으면_취소를_요청할_수_없다(DeliveryStatus started) {
    OrderShop shipped = OrderShop.restore(1L, UUID.randomUUID(), UUID.randomUUID(), "쇼핑몰",
        null, 0L, null, null, started, List.of(item(10_000L, 1, 0L)));
    OrderShop ready = OrderShop.restore(2L, UUID.randomUUID(), UUID.randomUUID(), "쇼핑몰",
        null, 0L, null, null, DeliveryStatus.READY_FOR_SHIPPING, List.of(item(5_000L, 1, 0L)));
    Order order = Order.restore(10L, UUID.randomUUID(), "ORD1", ACCOUNT_UUID, "idem",
        OrderSource.DIRECT, OrderStatus.PAID, null, null, null, 0L, null, RECEIVER,
        List.of(shipped, ready), NOW, NOW, null, 0L);

    assertErrorCode(() -> order.requestCancel(CANCEL_REQUEST, BUYER),
        OrderErrorCode.DELIVERY_ALREADY_STARTED);
    assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
  }

  @Test
  void 환불_요청_금액은_결제_전이면_0이고_결제_후면_남은_결제액이다() {
    Order unpaid = newOrder();
    Order paid = paidOrder();

    assertThat(unpaid.remainingPaidAmount()).isZero();
    assertThat(paid.remainingPaidAmount()).isEqualTo(paid.getFinalPaymentAmount());
  }

  @Test
  void 같은_취소_요청_키로_확정하면_환불액을_더해_취소하고_요청_정보를_지운다() {
    Order order = paidOrder();
    order.requestCancel(CANCEL_REQUEST, BUYER);

    order.confirmCancel(CANCEL_REQUEST, order.getFinalPaymentAmount(), LATER);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELED);
    assertThat(order.getCanceledAt()).isEqualTo(LATER);
    assertThat(order.getTotalRefundedAmount()).isEqualTo(order.getFinalPaymentAmount());
    assertThat(order.remainingPaidAmount()).isZero();
    assertThat(order.getCancelRequestUuid()).isNull();
    assertThat(order.getCancelReason()).isNull();
    assertThat(order.getStatusBeforeCancel()).isNull();
    assertThat(order.wasPaid()).isTrue();
    assertState(order, OrderItemStatus.CANCELED, DeliveryStatus.CANCELED);
  }

  @Test
  void 다른_취소_요청_키나_취소_요청이_없는_주문은_확정할_수_없다() {
    Order requested = newOrder();
    requested.requestCancel(CANCEL_REQUEST, BUYER);
    Order created = newOrder();

    assertErrorCode(() -> requested.confirmCancel(UUID.randomUUID(), 0L, LATER),
        OrderErrorCode.CANCEL_REQUEST_MISMATCH);
    assertErrorCode(() -> created.confirmCancel(CANCEL_REQUEST, 0L, LATER),
        OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
  }

  @Test
  void 결제_전_취소는_환불액_0으로_확정한다() {
    Order order = newOrder();
    order.requestCancel(CANCEL_REQUEST, BUYER);

    order.confirmCancel(CANCEL_REQUEST, 0L, LATER);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELED);
    assertThat(order.getTotalRefundedAmount()).isZero();
    assertThat(order.wasPaid()).isFalse();
  }

  @Test
  void 환불액이_음수이거나_남은_결제액보다_크면_확정하지_않는다() {
    Order paid = paidOrder();
    paid.requestCancel(CANCEL_REQUEST, BUYER);
    Order unpaid = newOrder();
    unpaid.requestCancel(CANCEL_REQUEST, BUYER);

    assertErrorCode(() -> paid.confirmCancel(CANCEL_REQUEST, -1L, LATER),
        OrderErrorCode.INVALID_ORDER_AMOUNT);
    assertErrorCode(
        () -> paid.confirmCancel(CANCEL_REQUEST, paid.getFinalPaymentAmount() + 1, LATER),
        OrderErrorCode.INVALID_ORDER_AMOUNT);
    assertErrorCode(() -> unpaid.confirmCancel(CANCEL_REQUEST, 1L, LATER),
        OrderErrorCode.INVALID_ORDER_AMOUNT);
    assertThat(paid.getStatus()).isEqualTo(OrderStatus.CANCEL_REQUESTED);
    assertThat(paid.getTotalRefundedAmount()).isZero();
  }

  @Test
  void 환불이_실패하면_결제_완료_상태로_돌아간다() {
    Order order = paidOrder();
    order.requestCancel(CANCEL_REQUEST, BUYER);

    order.revertCancelRequest(CANCEL_REQUEST);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    assertThat(order.getCancelRequestUuid()).isNull();
    assertThat(order.getCancelReason()).isNull();
    assertState(order, OrderItemStatus.PAID, DeliveryStatus.READY_FOR_SHIPPING);
  }

  @Test
  void 결제_실패나_만료는_결제_전_주문을_취소한다() {
    Order created = newOrder();
    Order requested = newOrder();
    requested.requestCancel(CANCEL_REQUEST, BUYER);

    created.cancelUnpaid(LATER);
    requested.cancelUnpaid(LATER);

    assertThat(created.getStatus()).isEqualTo(OrderStatus.CANCELED);
    assertThat(requested.getStatus()).isEqualTo(OrderStatus.CANCELED);
    assertThat(created.wasPaid()).isFalse();
  }

  @Test
  void 결제된_주문은_결제_실패로_취소할_수_없다() {
    Order order = paidOrder();

    assertErrorCode(() -> order.cancelUnpaid(LATER),
        OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
  }

  @Test
  void 결제_전_취소_요청_중에_승인되면_취소_요청을_유지하고_복귀_지점만_결제_완료가_된다() {
    Order order = newOrder();
    order.requestCancel(CANCEL_REQUEST, BUYER);

    order.markPaid(LATER);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCEL_REQUESTED);
    assertThat(order.getStatusBeforeCancel()).isEqualTo(OrderStatus.PAID);
    assertThat(order.wasPaid()).isTrue();
    assertErrorCode(() -> order.cancelUnpaid(LATER),
        OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);

    order.revertCancelRequest(CANCEL_REQUEST);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    assertState(order, OrderItemStatus.PAID, DeliveryStatus.READY_FOR_SHIPPING);
  }

  private Order newOrder() {
    return directOrder(shop(3_000L, item(10_000L, 1, 0L)), shop(0L, item(5_000L, 2, 0L)));
  }

  private Order paidOrder() {
    Order order = newOrder();
    order.markPaid(NOW);
    return order;
  }

  private void assertState(Order order, OrderItemStatus itemStatus,
      DeliveryStatus deliveryStatus) {
    assertThat(order.getShops()).allSatisfy(shop -> {
      assertThat(shop.getDeliveryStatus()).isEqualTo(deliveryStatus);
      assertThat(shop.getItems()).extracting(OrderItem::getStatus).containsOnly(itemStatus);
    });
  }

  private void assertErrorCode(ThrowingCallable callable, OrderErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
