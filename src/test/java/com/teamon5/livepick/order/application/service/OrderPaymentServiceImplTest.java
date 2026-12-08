package com.teamon5.livepick.order.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.msa.common.event.order.OrderCanceledEvent;
import com.msa.common.event.order.OrderPaidEvent;
import com.teamon5.livepick.order.domain.enums.CancelReason;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponQueryService;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderPaymentServiceImplTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 10, 0);
  private static final UUID PAYMENT_UUID = UUID.randomUUID();
  private static final long AMOUNT = 10_000L;

  @Mock
  private OrderRepository orderRepository;

  @Mock
  private OrderCouponQueryService orderCouponQueryService;

  @Mock
  private OrderEventPublishService orderEventPublishService;

  @InjectMocks
  private OrderPaymentServiceImpl orderPaymentService;

  @Test
  void 승인_금액이_맞으면_결제_완료로_저장하고_OrderPaid를_남긴다() {
    Order order = order(OrderStatus.CREATED, null);
    given(orderRepository.findByOrderUuid(order.getOrderUuid())).willReturn(Optional.of(order));
    given(orderRepository.save(order)).willReturn(order);
    given(orderCouponQueryService.getCoupons(order.getId())).willReturn(List.of());

    orderPaymentService.approve(order.getOrderUuid(), PAYMENT_UUID, AMOUNT, NOW);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    assertThat(order.getPaidAt()).isEqualTo(NOW);
    ArgumentCaptor<OrderPaidEvent> event = ArgumentCaptor.forClass(OrderPaidEvent.class);
    verify(orderEventPublishService).publish(event.capture());
    assertThat(event.getValue().paymentUuid()).isEqualTo(PAYMENT_UUID.toString());
  }

  @Test
  void 결제_전_취소_요청_중에_승인되면_결제_완료만_기록하고_OrderPaid를_남긴다() {
    Order order = order(OrderStatus.CREATED, null);
    order.requestCancel(UUID.randomUUID(), CancelReason.BUYER_REQUEST);
    given(orderRepository.findByOrderUuid(order.getOrderUuid())).willReturn(Optional.of(order));
    given(orderRepository.save(order)).willReturn(order);
    given(orderCouponQueryService.getCoupons(order.getId())).willReturn(List.of());

    orderPaymentService.approve(order.getOrderUuid(), PAYMENT_UUID, AMOUNT, NOW);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCEL_REQUESTED);
    assertThat(order.getStatusBeforeCancel()).isEqualTo(OrderStatus.PAID);
    verify(orderEventPublishService).publish(any(OrderPaidEvent.class));
  }

  @Test
  void 승인_금액이_다르면_주문을_바꾸지_않고_이벤트도_남기지_않는다() {
    Order order = order(OrderStatus.CREATED, null);
    given(orderRepository.findByOrderUuid(order.getOrderUuid())).willReturn(Optional.of(order));

    orderPaymentService.approve(order.getOrderUuid(), PAYMENT_UUID, AMOUNT - 1, NOW);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
    verify(orderRepository, never()).save(any());
    verify(orderEventPublishService, never()).publish(any());
  }

  @Test
  void 이미_취소된_주문의_승인은_건너뛴다() {
    Order order = order(OrderStatus.CANCELED, NOW.minusMinutes(1));
    given(orderRepository.findByOrderUuid(order.getOrderUuid())).willReturn(Optional.of(order));

    orderPaymentService.approve(order.getOrderUuid(), PAYMENT_UUID, AMOUNT, NOW);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELED);
    verify(orderRepository, never()).save(any());
    verify(orderEventPublishService, never()).publish(any());
  }

  @Test
  void 없는_주문의_결제_이벤트는_건너뛴다() {
    UUID orderUuid = UUID.randomUUID();
    given(orderRepository.findByOrderUuid(orderUuid)).willReturn(Optional.empty());

    orderPaymentService.approve(orderUuid, PAYMENT_UUID, AMOUNT, NOW);
    orderPaymentService.fail(orderUuid, NOW);

    verify(orderRepository, never()).save(any());
    verify(orderEventPublishService, never()).publish(any());
  }

  @Test
  void 결제_실패면_주문을_취소하고_OrderCanceled를_남긴다() {
    Order order = order(OrderStatus.CREATED, null);
    given(orderRepository.findByOrderUuid(order.getOrderUuid())).willReturn(Optional.of(order));
    given(orderRepository.save(order)).willReturn(order);
    given(orderCouponQueryService.getCoupons(order.getId())).willReturn(List.of());

    orderPaymentService.fail(order.getOrderUuid(), NOW);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELED);
    assertThat(order.getCanceledAt()).isEqualTo(NOW);
    ArgumentCaptor<OrderCanceledEvent> event = ArgumentCaptor.forClass(OrderCanceledEvent.class);
    verify(orderEventPublishService).publish(event.capture());
    assertThat(event.getValue().reason()).isEqualTo("PAYMENT_FAILED");
    assertThat(event.getValue().wasPaid()).isFalse();
  }

  @Test
  void 이미_결제된_주문의_결제_실패는_건너뛴다() {
    Order order = order(OrderStatus.CREATED, null);
    order.markPaid(NOW.minusMinutes(1));
    given(orderRepository.findByOrderUuid(order.getOrderUuid())).willReturn(Optional.of(order));

    orderPaymentService.fail(order.getOrderUuid(), NOW);

    assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    verify(orderRepository, never()).save(any());
    verify(orderEventPublishService, never()).publish(any());
  }

  private static Order order(OrderStatus status, LocalDateTime canceledAt) {
    OrderItem item = OrderItem.restore(30L, UUID.randomUUID(), UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("머그", null, null, null), AMOUNT,
        AMOUNT, 1, 0L, status == OrderStatus.CANCELED
            ? OrderItemStatus.CANCELED : OrderItemStatus.ORDERED);
    OrderShop shop = OrderShop.restore(20L, UUID.randomUUID(), UUID.randomUUID(), "쇼핑몰",
        null, 0L, null, null, status == OrderStatus.CANCELED
            ? DeliveryStatus.CANCELED : DeliveryStatus.BEFORE_PAYMENT, List.of(item));
    return Order.restore(10L, UUID.randomUUID(), "ORD1", UUID.randomUUID(), "idem",
        OrderSource.DIRECT, status, null, null, null, 0L, null,
        new Receiver("홍길동", "010-1234-5678", "06236", "서울시", null, null, null),
        List.of(shop), NOW.minusMinutes(5), null, canceledAt, 0L);
  }
}
