package com.teamon5.livepick.order.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.core.error.ErrorCode;
import com.msa.common.core.page.PageResult;
import com.teamon5.livepick.order.application.dto.AppliedCoupon;
import com.teamon5.livepick.order.application.dto.OrderDetail;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.ordercoupon.application.dto.OrderCouponInfo;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponQueryService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderQueryServiceImplTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final BigDecimal RATE = new BigDecimal("10.00");
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 10, 0);

  @Mock
  private OrderRepository orderRepository;

  @Mock
  private OrderCouponQueryService orderCouponQueryService;

  @InjectMocks
  private OrderQueryServiceImpl orderQueryService;

  @Test
  void 주문일_기간은_시작일_0시부터_종료일_다음날_0시_전까지로_조회한다() {
    PageResult<Order> page = PageResult.of(List.of(), 0, 20, 0);
    given(orderRepository.findAllByAccount(ACCOUNT, OrderStatus.PAID,
        LocalDate.of(2026, 12, 1).atStartOfDay(), LocalDate.of(2026, 12, 4).atStartOfDay(), 0,
        20)).willReturn(page);

    PageResult<Order> result = orderQueryService.getMyOrders(ACCOUNT, OrderStatus.PAID,
        LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3), 0, 20);

    assertThat(result).isSameAs(page);
  }

  @Test
  void 시작일이_종료일보다_늦으면_조회하지_않는다() {
    assertErrorCode(() -> orderQueryService.getMyOrders(ACCOUNT, null, LocalDate.of(2026, 12, 3),
        LocalDate.of(2026, 12, 1), 0, 20), OrderErrorCode.INVALID_ORDER_SEARCH_PERIOD);
    verifyNoInteractions(orderRepository);
  }

  @Test
  void 계정_헤더가_없으면_401로_거절한다() {
    assertErrorCode(() -> orderQueryService.getMyOrders(null, null, null, null, 0, 20),
        CommonErrorCode.UNAUTHORIZED);
    assertErrorCode(() -> orderQueryService.getMyOrder(null, UUID.randomUUID()),
        CommonErrorCode.UNAUTHORIZED);
  }

  @Test
  void 내_주문_상세는_쿠폰을_쇼핑몰_주문_UUID로_바꿔_함께_돌려준다() {
    Order order = savedOrder(ACCOUNT);
    OrderShop shop = order.getShops().get(0);
    given(orderRepository.findByOrderUuid(order.getOrderUuid())).willReturn(Optional.of(order));
    given(orderCouponQueryService.getCoupons(order.getId())).willReturn(List.of(
        new OrderCouponInfo(shop.getId(), "쇼핑몰 쿠폰", "SELLER", "FIXED", 500L, null, null,
            0L, 500L, "RESERVED", UUID.randomUUID(), UUID.randomUUID()),
        new OrderCouponInfo(null, "전체 쿠폰", "PLATFORM", "PERCENT", null, RATE, 1_000L,
            3_000L, 300L, "RESERVED", UUID.randomUUID(), UUID.randomUUID())));

    OrderDetail detail = orderQueryService.getMyOrder(ACCOUNT, order.getOrderUuid());

    assertThat(detail.order()).isSameAs(order);
    assertThat(detail.coupons()).containsExactly(
        new AppliedCoupon(shop.getOrderShopUuid(), "쇼핑몰 쿠폰", "SELLER", "FIXED", 500L, null,
            null, 0L, 500L),
        new AppliedCoupon(null, "전체 쿠폰", "PLATFORM", "PERCENT", null, RATE, 1_000L, 3_000L,
            300L));
  }

  @Test
  void 남의_주문이거나_없는_주문은_같은_404로_응답한다() {
    Order others = savedOrder(UUID.randomUUID());
    UUID missing = UUID.randomUUID();
    given(orderRepository.findByOrderUuid(others.getOrderUuid())).willReturn(Optional.of(others));
    given(orderRepository.findByOrderUuid(missing)).willReturn(Optional.empty());

    assertErrorCode(() -> orderQueryService.getMyOrder(ACCOUNT, others.getOrderUuid()),
        OrderErrorCode.ORDER_NOT_FOUND);
    assertErrorCode(() -> orderQueryService.getMyOrder(ACCOUNT, missing),
        OrderErrorCode.ORDER_NOT_FOUND);
    verify(orderCouponQueryService, never()).getCoupons(any());
  }

  private Order savedOrder(UUID account) {
    OrderItem item = OrderItem.restore(30L, UUID.randomUUID(), UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("상품", null, null, null), 10_000L,
        10_000L, 1, 0L, OrderItemStatus.ORDERED);
    OrderShop shop = OrderShop.restore(20L, UUID.randomUUID(), UUID.randomUUID(), "쇼핑몰", null,
        0L, null, null, DeliveryStatus.BEFORE_PAYMENT, List.of(item));
    return Order.restore(10L, UUID.randomUUID(), "ORD1", account, "idem", OrderSource.DIRECT,
        OrderStatus.CREATED, null, null, null, 0L, null,
        new Receiver("홍길동", "010", "06236", "서울", null, null, null), List.of(shop), NOW,
        null, null, 0L);
  }

  private void assertErrorCode(ThrowingCallable callable, ErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
