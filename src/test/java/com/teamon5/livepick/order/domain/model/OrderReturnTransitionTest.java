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
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.time.LocalDateTime;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class OrderReturnTransitionTest {

  private static final LocalDateTime LATER = NOW.plusDays(1);
  private static final UUID CANCEL_REQUEST = UUID.randomUUID();

  @Test
  void 배송_완료된_주문은_반품을_신청하면_쇼핑몰_묶음이_반품_요청이_된다() {
    Order order = deliveredOrder();

    order.requestReturn(shopUuid(order));

    assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    assertState(order, OrderItemStatus.RETURN_REQUESTED, DeliveryStatus.RETURN_REQUESTED);
  }

  @Test
  void 배송이_끝나지_않은_주문은_반품을_신청할_수_없다() {
    Order order = directOrder(shop(3_000L, item(10_000L, 1, 0L)));
    order.markPaid(NOW);

    assertErrorCode(() -> order.requestReturn(shopUuid(order)),
        OrderErrorCode.RETURN_NOT_AVAILABLE);
  }

  @Test
  void 구매_확정된_주문은_반품을_신청할_수_없다() {
    Order order = deliveredOrder();
    order.complete(LATER);

    assertErrorCode(() -> order.requestReturn(shopUuid(order)),
        OrderErrorCode.RETURN_NOT_AVAILABLE);
  }

  @Test
  void 반품_요청_중에는_다시_신청하거나_구매_확정할_수_없다() {
    Order order = deliveredOrder();
    order.requestReturn(shopUuid(order));

    assertErrorCode(() -> order.requestReturn(shopUuid(order)),
        OrderErrorCode.RETURN_NOT_AVAILABLE);
    assertErrorCode(() -> order.complete(LATER), OrderErrorCode.DELIVERY_NOT_COMPLETED);
    assertErrorCode(() -> order.requestCancel(UUID.randomUUID(), CancelReason.BUYER_REQUEST),
        OrderErrorCode.DELIVERY_ALREADY_STARTED);
  }

  @Test
  void 여러_쇼핑몰_주문은_반품을_신청할_수_없다() {
    Order order = directOrder(shop(3_000L, item(10_000L, 1, 0L)), shop(0L, item(5_000L, 1, 0L)));
    order.markPaid(NOW);

    assertErrorCode(() -> order.requestReturn(shopUuid(order)),
        OrderErrorCode.MULTI_SHOP_ORDER_RETURN_NOT_SUPPORTED);
  }

  @Test
  void 없는_쇼핑몰_묶음은_찾을_수_없다() {
    Order order = deliveredOrder();

    assertErrorCode(() -> order.requestReturn(UUID.randomUUID()), OrderErrorCode.ORDER_NOT_FOUND);
  }

  @Test
  void 반품을_거절하면_배송_완료로_돌아가_구매_확정할_수_있다() {
    Order order = returnRequestedOrder();

    order.rejectReturn(shopUuid(order));

    assertState(order, OrderItemStatus.PAID, DeliveryStatus.DELIVERED);
    order.complete(LATER);
    assertThat(order.isCompleted()).isTrue();
  }

  @Test
  void 반품_요청이_아닌_묶음은_승인하거나_거절할_수_없다() {
    Order order = deliveredOrder();

    assertErrorCode(() -> order.rejectReturn(shopUuid(order)),
        OrderErrorCode.INVALID_RETURN_STATUS_TRANSITION);
    assertErrorCode(() -> order.approveReturn(shopUuid(order), CANCEL_REQUEST),
        OrderErrorCode.INVALID_RETURN_STATUS_TRANSITION);
  }

  @Test
  void 반품을_승인하면_반품_사유로_취소_요청이_되고_배송은_반품_요청으로_남는다() {
    Order order = returnRequestedOrder();

    order.approveReturn(shopUuid(order), CANCEL_REQUEST);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCEL_REQUESTED);
    assertThat(order.getStatusBeforeCancel()).isEqualTo(OrderStatus.PAID);
    assertThat(order.getCancelRequestUuid()).isEqualTo(CANCEL_REQUEST);
    assertThat(order.getCancelReason()).isEqualTo(CancelReason.SELLER_APPROVED_RETURN);
    assertThat(order.isReturnCancelRequested()).isTrue();
    assertState(order, OrderItemStatus.RETURN_REQUESTED, DeliveryStatus.RETURN_REQUESTED);
  }

  @Test
  void 승인된_반품의_환불이_끝나면_주문은_취소되고_배송은_반품_완료가_된다() {
    Order order = returnRequestedOrder();
    order.approveReturn(shopUuid(order), CANCEL_REQUEST);

    order.confirmCancel(CANCEL_REQUEST, order.remainingPaidAmount(), LATER);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELED);
    assertThat(order.getCanceledAt()).isEqualTo(LATER);
    assertThat(order.remainingPaidAmount()).isZero();
    assertState(order, OrderItemStatus.REFUNDED, DeliveryStatus.RETURNED);
  }

  @Test
  void 승인된_반품의_환불이_실패하면_반품_요청으로_돌아가_다시_승인할_수_있다() {
    Order order = returnRequestedOrder();
    order.approveReturn(shopUuid(order), CANCEL_REQUEST);

    order.revertCancelRequest(CANCEL_REQUEST);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    assertThat(order.getCancelReason()).isNull();
    assertState(order, OrderItemStatus.RETURN_REQUESTED, DeliveryStatus.RETURN_REQUESTED);
    order.approveReturn(shopUuid(order), UUID.randomUUID());
    assertThat(order.isReturnCancelRequested()).isTrue();
  }

  private Order deliveredOrder() {
    Order order = directOrder(shop(3_000L, item(10_000L, 1, 0L)));
    order.markPaid(NOW);
    order.updateDelivery(shopUuid(order), DeliveryStatus.IN_DELIVERY, "CJ", "1234", NOW);
    order.updateDelivery(shopUuid(order), DeliveryStatus.DELIVERED, null, null, NOW);
    return order;
  }

  private Order returnRequestedOrder() {
    Order order = deliveredOrder();
    order.requestReturn(shopUuid(order));
    return order;
  }

  private static UUID shopUuid(Order order) {
    return order.getShops().get(0).getOrderShopUuid();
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
