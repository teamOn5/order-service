package com.teamon5.livepick.order.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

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
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponCommand;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandService;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderCommandServiceImplTest {

  private static final CouponDiscount DISCOUNT = new CouponDiscount(UUID.randomUUID(),
      UUID.randomUUID(), "5천원 할인", null, "FIXED", 5_000L, null, null, 0L, 500L);

  @Mock
  private OrderRepository orderRepository;

  @Mock
  private OrderCouponCommandService orderCouponCommandService;

  @Mock
  private OrderEventPublishService orderEventPublishService;

  @InjectMocks
  private OrderCommandServiceImpl orderCommandService;

  @Test
  void 주문을_저장하고_쿠폰을_적용한_쇼핑몰_주문의_저장_id로_쿠폰_스냅샷을_저장한다() {
    Order saved = savedOrder();
    OrderShop withCoupon = saved.getShops().get(0);
    given(orderRepository.save(saved)).willReturn(saved);

    Order result = orderCommandService.create(saved,
        Map.of(withCoupon.getOrderShopUuid(), DISCOUNT));

    assertThat(result).isSameAs(saved);
    verify(orderCouponCommandService).saveAppliedCoupons(10L,
        List.of(new OrderCouponCommand(withCoupon.getId(), DISCOUNT)));
  }

  @Test
  void 쿠폰이_없으면_빈_목록으로_넘긴다() {
    Order saved = savedOrder();
    given(orderRepository.save(saved)).willReturn(saved);

    orderCommandService.create(saved, Map.of());

    verify(orderCouponCommandService).saveAppliedCoupons(10L, List.of());
  }

  @Test
  void 저장한_주문으로_OrderCreated_이벤트를_발행한다() {
    Order saved = savedOrder();
    OrderShop withCoupon = saved.getShops().get(0);
    given(orderRepository.save(saved)).willReturn(saved);

    orderCommandService.create(saved, Map.of(withCoupon.getOrderShopUuid(), DISCOUNT));

    verify(orderEventPublishService).publish(OrderEventPayloads.created(saved,
        Map.of(withCoupon.getOrderShopUuid(), DISCOUNT)));
  }

  private static Order savedOrder() {
    return Order.restore(10L, UUID.randomUUID(), "ORD1", UUID.randomUUID(), "idem",
        OrderSource.DIRECT, OrderStatus.CREATED, null, null, null, 0L, null,
        new Receiver("홍길동", "010-1234-5678", "06236", "서울시", null, null, null),
        List.of(shop(20L, 500L), shop(21L, 0L)), LocalDateTime.now(), null, null, 0L);
  }

  private static OrderShop shop(Long id, long discount) {
    OrderItem item = OrderItem.restore(id + 100, UUID.randomUUID(), UUID.randomUUID(), null,
        null, PurchaseSource.productPage(), new ProductSnapshot("상품", null, null, null),
        10_000L, 10_000L, 1, discount, OrderItemStatus.ORDERED);
    return OrderShop.restore(id, UUID.randomUUID(), UUID.randomUUID(), "쇼핑몰", null, 0L, null,
        null, DeliveryStatus.BEFORE_PAYMENT, List.of(item));
  }
}
