package com.teamon5.livepick.order.domain.model;

import static com.teamon5.livepick.order.domain.model.OrderFixtures.ACCOUNT_UUID;
import static com.teamon5.livepick.order.domain.model.OrderFixtures.NOW;
import static com.teamon5.livepick.order.domain.model.OrderFixtures.RECEIVER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.CancelReason;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.enums.PurchaseChannel;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderRestoreTest {

  private static final UUID CANCEL_REQUEST = UUID.randomUUID();

  @Test
  void 저장된_값으로_주문을_복원하고_금액은_상품에서_다시_계산한다() {
    OrderItem item = restoredItem(10_000L, 2, 1_000L);
    OrderShop shop = OrderShop.restore(2L, UUID.randomUUID(), UUID.randomUUID(), "쇼핑몰", null,
        3_000L, "{}", null, DeliveryStatus.READY_FOR_SHIPPING, List.of(item));

    Order order = Order.restore(1L, UUID.randomUUID(), "ORD1", ACCOUNT_UUID, "idem",
        OrderSource.DIRECT, OrderStatus.CANCEL_REQUESTED, OrderStatus.PAID, CANCEL_REQUEST,
        CancelReason.SELLER_REQUEST, 0L, null, RECEIVER, List.of(shop), NOW, NOW.plusMinutes(1),
        null, 3L);

    assertThat(order.getId()).isEqualTo(1L);
    assertThat(order.getVersion()).isEqualTo(3L);
    assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCEL_REQUESTED);
    assertThat(order.getStatusBeforeCancel()).isEqualTo(OrderStatus.PAID);
    assertThat(order.getCancelRequestUuid()).isEqualTo(CANCEL_REQUEST);
    assertThat(order.getCancelReason()).isEqualTo(CancelReason.SELLER_REQUEST);
    assertThat(order.wasPaid()).isTrue();
    assertThat(order.getFinalPaymentAmount()).isEqualTo(22_000L);
    assertThat(shop.getId()).isEqualTo(2L);
    assertThat(shop.getDeliveryStatus()).isEqualTo(DeliveryStatus.READY_FOR_SHIPPING);
    assertThat(item.getId()).isEqualTo(3L);
    assertThat(item.getStatus()).isEqualTo(OrderItemStatus.CANCEL_REQUESTED);
  }

  @Test
  void 복원한_주문도_같은_규칙으로_상태를_바꾼다() {
    OrderShop shop = OrderShop.restore(2L, UUID.randomUUID(), UUID.randomUUID(), "쇼핑몰", null,
        0L, null, null, DeliveryStatus.READY_FOR_SHIPPING,
        List.of(restoredItem(5_000L, 1, 0L)));
    Order order = Order.restore(1L, UUID.randomUUID(), "ORD1", ACCOUNT_UUID, "idem",
        OrderSource.DIRECT, OrderStatus.CANCEL_REQUESTED, OrderStatus.PAID, CANCEL_REQUEST,
        CancelReason.BUYER_REQUEST, 0L, null, RECEIVER, List.of(shop), NOW, NOW, null, 0L);

    order.revertCancelRequest(CANCEL_REQUEST);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    assertThat(shop.getItems()).extracting(OrderItem::getStatus)
        .containsOnly(OrderItemStatus.PAID);
  }

  @Test
  void 저장된_값이_규칙을_어기면_복원하지_않는다() {
    assertThatThrownBy(() -> restoredItem(1_000L, 0, 0L))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OrderErrorCode.INVALID_ORDER_ITEM_QUANTITY);
  }

  private OrderItem restoredItem(long price, int quantity, long discount) {
    return OrderItem.restore(3L, UUID.randomUUID(), UUID.randomUUID(), null, null,
        new PurchaseSource(PurchaseChannel.LIVE, UUID.randomUUID(), "라이브"),
        new ProductSnapshot("상품", null, null, null), price, price, quantity, discount,
        OrderItemStatus.CANCEL_REQUESTED);
  }
}
