package com.teamon5.livepick.order.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.core.error.ErrorCode;
import com.msa.common.core.page.PageResult;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.order.domain.model.SellerOrder;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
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
class SellerOrderQueryServiceImplTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID SHOP = UUID.randomUUID();
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 10, 0);

  @Mock
  private OrderRepository orderRepository;

  @InjectMocks
  private SellerOrderQueryServiceImpl sellerOrderQueryService;

  @Test
  void 쇼핑몰_주문_목록은_조건과_주문일_기간을_저장소_조회_범위로_바꿔_넘긴다() {
    PageResult<SellerOrder> page = PageResult.of(List.of(), 0, 20, 0);
    given(orderRepository.findAllByShopAfterPayment(SHOP, OrderStatus.PAID,
        DeliveryStatus.READY_FOR_SHIPPING, LocalDate.of(2026, 12, 1).atStartOfDay(),
        LocalDate.of(2026, 12, 4).atStartOfDay(), 0, 20)).willReturn(page);

    PageResult<SellerOrder> result = sellerOrderQueryService.getShopOrders(ACCOUNT, SHOP,
        OrderStatus.PAID, DeliveryStatus.READY_FOR_SHIPPING, LocalDate.of(2026, 12, 1),
        LocalDate.of(2026, 12, 3), 0, 20);

    assertThat(result).isSameAs(page);
  }

  @Test
  void 로그인하지_않았거나_기간이_뒤집히면_조회하지_않는다() {
    assertErrorCode(() -> sellerOrderQueryService.getShopOrders(null, SHOP, null, null, null,
        null, 0, 20), CommonErrorCode.UNAUTHORIZED);
    assertErrorCode(() -> sellerOrderQueryService.getShopOrder(null, SHOP, UUID.randomUUID()),
        CommonErrorCode.UNAUTHORIZED);
    assertErrorCode(() -> sellerOrderQueryService.getShopOrders(ACCOUNT, SHOP, null, null,
            LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 1), 0, 20),
        OrderErrorCode.INVALID_ORDER_SEARCH_PERIOD);
    verifyNoInteractions(orderRepository);
  }

  @Test
  void 결제된_쇼핑몰_주문은_상세를_돌려준다() {
    SellerOrder order = sellerOrder(DeliveryStatus.READY_FOR_SHIPPING);
    UUID orderShopUuid = order.shop().getOrderShopUuid();
    given(orderRepository.findByShopAndOrderShopUuid(SHOP, orderShopUuid))
        .willReturn(Optional.of(order));

    assertThat(sellerOrderQueryService.getShopOrder(ACCOUNT, SHOP, orderShopUuid))
        .isSameAs(order);
  }

  @Test
  void 결제_전이거나_다른_쇼핑몰_주문이면_404로_응답한다() {
    SellerOrder unpaid = sellerOrder(DeliveryStatus.BEFORE_PAYMENT);
    UUID unpaidUuid = unpaid.shop().getOrderShopUuid();
    UUID othersUuid = UUID.randomUUID();
    given(orderRepository.findByShopAndOrderShopUuid(SHOP, unpaidUuid))
        .willReturn(Optional.of(unpaid));
    given(orderRepository.findByShopAndOrderShopUuid(SHOP, othersUuid))
        .willReturn(Optional.empty());

    assertErrorCode(() -> sellerOrderQueryService.getShopOrder(ACCOUNT, SHOP, unpaidUuid),
        OrderErrorCode.ORDER_NOT_FOUND);
    assertErrorCode(() -> sellerOrderQueryService.getShopOrder(ACCOUNT, SHOP, othersUuid),
        OrderErrorCode.ORDER_NOT_FOUND);
  }

  private SellerOrder sellerOrder(DeliveryStatus deliveryStatus) {
    OrderItem item = OrderItem.restore(30L, UUID.randomUUID(), UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("상품", null, null, null), 10_000L,
        10_000L, 1, 0L, OrderItemStatus.ORDERED);
    OrderShop shop = OrderShop.restore(20L, UUID.randomUUID(), SHOP, "쇼핑몰", null, 0L, null,
        null, deliveryStatus, List.of(item));
    return new SellerOrder(UUID.randomUUID(), "ORD1", OrderStatus.PAID,
        new Receiver("홍길동", "010", "06236", "서울", null, null, null), NOW, NOW, shop);
  }

  private void assertErrorCode(ThrowingCallable callable, ErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
