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

class OrderCompleteTest {

  private static final LocalDateTime COMPLETED = NOW.plusDays(5);

  @Test
  void 모든_쇼핑몰의_배송이_끝난_결제_완료_주문은_구매_확정된다() {
    Order order = paidOrder();
    order.getShops().forEach(shop -> deliver(order, shop));

    order.complete(COMPLETED);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.COMPLETED);
    assertThat(order.getCompletedAt()).isEqualTo(COMPLETED);
    assertThat(order.isCompleted()).isTrue();
  }

  @Test
  void 배송이_끝나지_않은_쇼핑몰이_있으면_409() {
    Order order = paidOrder();
    deliver(order, order.getShops().get(0));

    assertErrorCode(() -> order.complete(COMPLETED), OrderErrorCode.DELIVERY_NOT_COMPLETED);
    assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    assertThat(order.getCompletedAt()).isNull();
  }

  @Test
  void 결제_완료가_아닌_주문은_구매_확정할_수_없다() {
    Order unpaid = newOrder();
    Order cancelRequested = paidOrder();
    cancelRequested.requestCancel(UUID.randomUUID(), CancelReason.BUYER_REQUEST);

    for (Order order : new Order[] {unpaid, cancelRequested}) {
      assertErrorCode(() -> order.complete(COMPLETED),
          OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
    }
  }

  @Test
  void 이미_구매_확정한_주문은_다시_확정할_수_없다() {
    Order order = paidOrder();
    order.getShops().forEach(shop -> deliver(order, shop));
    order.complete(COMPLETED);

    assertErrorCode(() -> order.complete(COMPLETED.plusDays(1)),
        OrderErrorCode.INVALID_ORDER_STATUS_TRANSITION);
    assertThat(order.getCompletedAt()).isEqualTo(COMPLETED);
  }

  private static void deliver(Order order, OrderShop shop) {
    order.updateDelivery(shop.getOrderShopUuid(), DeliveryStatus.IN_DELIVERY, "CJ", "1234",
        NOW.plusDays(1));
    order.updateDelivery(shop.getOrderShopUuid(), DeliveryStatus.DELIVERED, null, null,
        NOW.plusDays(2));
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
