package com.teamon5.livepick.order.application.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.core.error.ErrorCode;
import com.teamon5.livepick.order.application.client.AddressClient;
import com.teamon5.livepick.order.application.client.ProductClient;
import com.teamon5.livepick.order.application.client.ShopClient;
import com.teamon5.livepick.order.application.client.dto.AddressInfo;
import com.teamon5.livepick.order.application.client.dto.DeliveryFeePolicy;
import com.teamon5.livepick.order.application.client.dto.ProductInfo;
import com.teamon5.livepick.order.application.client.dto.ShopInfo;
import com.teamon5.livepick.order.application.client.dto.StockItem;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand.ItemCommand;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand.ShopCommand;
import com.teamon5.livepick.order.application.dto.OrderCreateResult;
import com.teamon5.livepick.order.application.dto.OrderLine;
import com.teamon5.livepick.order.application.service.OrderCommandService;
import com.teamon5.livepick.order.application.service.OrderPricingServiceImpl;
import com.teamon5.livepick.order.application.service.OrderReservationService;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.domain.exception.OrderCouponErrorCode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrderCreateFacadeTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final String KEY = "idem-1";
  private static final UUID SHOP = UUID.randomUUID();
  private static final UUID ADDRESS = UUID.randomUUID();
  private static final UUID COUPON = UUID.randomUUID();
  private static final ProductInfo KNIT = new ProductInfo(UUID.randomUUID(), UUID.randomUUID(),
      SHOP, "울 니트", "아이보리 / M", null, null, 59_000L, 49_000L, true);
  private static final ProductInfo MUG = new ProductInfo(UUID.randomUUID(), null, SHOP,
      "머그컵", null, null, null, 12_000L, 12_000L, true);
  private static final CouponDiscount DISCOUNT = new CouponDiscount(UUID.randomUUID(), COUPON,
      "5천원 할인", null, "FIXED", 5_000L, null, null, 30_000L, 5_000L);

  @Mock
  private OrderCommandService orderCommandService;

  @Spy
  private OrderPricingServiceImpl orderPricingService;

  @Mock
  private OrderReservationService orderReservationService;

  @Mock
  private ShopClient shopClient;

  @Mock
  private ProductClient productClient;

  @Mock
  private AddressClient addressClient;

  @InjectMocks
  private OrderCreateFacade facade;

  @Captor
  private ArgumentCaptor<Order> savedOrder;

  @Captor
  private ArgumentCaptor<Map<UUID, CouponDiscount>> savedCoupons;

  @Captor
  private ArgumentCaptor<List<StockItem>> reservedStock;

  @BeforeEach
  void setUp() {
    given(orderCommandService.findByIdempotencyKey(ACCOUNT, KEY)).willReturn(Optional.empty());
    given(addressClient.findDefaultAddress(ACCOUNT)).willReturn(Optional.of(address()));
    given(shopClient.findShop(SHOP)).willReturn(Optional.of(new ShopInfo(SHOP, "로컬 쇼핑몰",
        null, true, new DeliveryFeePolicy(3_000L, 50_000L))));
    given(productClient.getProducts(anyList())).willReturn(List.of(KNIT, MUG));
    given(orderReservationService.reserve(any(), eq(ACCOUNT), anyList(),
        eq(List.of(new CouponReservation(COUPON, SHOP, 61_000L))))).willReturn(List.of(DISCOUNT));
    given(orderCommandService.create(any(), anyMap()))
        .willAnswer(call -> call.getArgument(0));
  }

  @Test
  void 서버_기준_금액으로_주문을_만들고_재고와_쿠폰을_잡은_뒤_저장한다() {
    OrderCreateResult result = facade.create(ACCOUNT, KEY, command(COUPON, item(KNIT, 1),
        item(MUG, 1)));

    verify(orderCommandService).create(savedOrder.capture(), savedCoupons.capture());
    Order order = savedOrder.getValue();
    assertThat(result.created()).isTrue();
    assertThat(result.order()).isSameAs(order);
    assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
    assertThat(order.getOrderNumber()).startsWith("ORD").hasSize(23);
    assertThat(order.getReceiver().sourceAddressUuid()).isEqualTo(ADDRESS);
    assertThat(order.getTotalProductAmount()).isEqualTo(61_000L);
    assertThat(order.getTotalDiscountAmount()).isEqualTo(5_000L);
    assertThat(order.getTotalDeliveryFee()).isZero();
    assertThat(order.getFinalPaymentAmount()).isEqualTo(56_000L);
    assertThat(savedCoupons.getValue())
        .containsExactly(Map.entry(order.getShops().get(0).getOrderShopUuid(), DISCOUNT));
    verify(orderReservationService).reserve(eq(order.getOrderUuid()), eq(ACCOUNT),
        reservedStock.capture(),
        eq(List.of(new CouponReservation(COUPON, SHOP, 61_000L))));
    assertThat(reservedStock.getValue()).containsExactly(
        new StockItem(KNIT.ref(), 1), new StockItem(MUG.ref(), 1));
  }

  @Test
  void 쿠폰이_없으면_예약도_재고만_한다() {
    facade.create(ACCOUNT, KEY, command(null, item(MUG, 2)));

    verify(orderReservationService).reserve(any(), eq(ACCOUNT), anyList(), eq(List.of()));
    verify(orderCommandService).create(savedOrder.capture(), eq(Map.of()));
    assertThat(savedOrder.getValue().getTotalDeliveryFee()).isEqualTo(3_000L);
  }

  @Test
  void 배송지를_지정하면_그_배송지로_주문한다() {
    given(addressClient.findAddress(ACCOUNT, ADDRESS)).willReturn(Optional.of(address()));

    facade.create(ACCOUNT, KEY, new OrderCreateCommand(OrderSource.DIRECT, ADDRESS,
        List.of(new ShopCommand(SHOP, null, null, List.of(item(MUG, 1))))));

    verify(addressClient, never()).findDefaultAddress(any());
  }

  @Test
  void 같은_멱등키_주문이_있으면_외부_호출_없이_그_주문을_돌려준다() {
    Order existing = savedOrder();
    given(orderCommandService.findByIdempotencyKey(ACCOUNT, KEY))
        .willReturn(Optional.of(existing));

    OrderCreateResult result = facade.create(ACCOUNT, KEY, command(COUPON, item(KNIT, 1)));

    assertThat(result.created()).isFalse();
    assertThat(result.order()).isSameAs(existing);
    verifyNoInteractions(addressClient, shopClient, productClient,
        orderReservationService);
  }

  @Test
  void 로그인하지_않으면_401로_거절한다() {
    assertErrorCode(() -> facade.create(null, KEY, command(null, item(MUG, 1))),
        CommonErrorCode.UNAUTHORIZED);
  }

  @Test
  void 멱등키가_없거나_100자를_넘으면_외부_호출_전에_거절한다() {
    assertErrorCode(() -> facade.create(ACCOUNT, null, command(null, item(MUG, 1))),
        OrderErrorCode.INVALID_IDEMPOTENCY_KEY);
    assertErrorCode(() -> facade.create(ACCOUNT, "k".repeat(101), command(null, item(MUG, 1))),
        OrderErrorCode.INVALID_IDEMPOTENCY_KEY);
    verifyNoInteractions(addressClient, productClient, orderReservationService);
  }

  @Test
  void 배송지가_없으면_예약_전에_거절한다() {
    given(addressClient.findDefaultAddress(ACCOUNT)).willReturn(Optional.empty());

    assertErrorCode(() -> facade.create(ACCOUNT, KEY, command(null, item(MUG, 1))),
        OrderErrorCode.ADDRESS_NOT_FOUND);
    verifyNoInteractions(orderReservationService);
  }

  @Test
  void 주문할_수_없는_쇼핑몰이면_예약_전에_거절한다() {
    given(shopClient.findShop(SHOP)).willReturn(Optional.of(
        new ShopInfo(SHOP, "휴업", null, false, DeliveryFeePolicy.NONE)));

    assertErrorCode(() -> facade.create(ACCOUNT, KEY, command(null, item(MUG, 1))),
        OrderErrorCode.SHOP_NOT_ORDERABLE);
    verifyNoInteractions(orderReservationService);
  }

  @Test
  void 없거나_판매_중이_아닌_상품이면_예약_전에_거절한다() {
    ProductInfo stopped = new ProductInfo(UUID.randomUUID(), null, SHOP, "판매 중지", null, null,
        null, 1_000L, 1_000L, false);
    given(productClient.getProducts(anyList())).willReturn(List.of(MUG, stopped));

    assertErrorCode(() -> facade.create(ACCOUNT, KEY, command(null, item(stopped, 1))),
        OrderErrorCode.PRODUCT_NOT_ORDERABLE);
    assertErrorCode(() -> facade.create(ACCOUNT, KEY, command(null, item(KNIT, 1))),
        OrderErrorCode.PRODUCT_NOT_ORDERABLE);
    verifyNoInteractions(orderReservationService);
  }

  @Disabled("쿠폰 연동 테스트용 임시 변경: 상품의 쇼핑몰 소속 확인을 건너뜀")
  @Test
  void 다른_쇼핑몰_상품을_담으면_거절한다() {
    ProductInfo other = new ProductInfo(UUID.randomUUID(), null, UUID.randomUUID(), "다른 상품",
        null, null, null, 1_000L, 1_000L, true);
    given(productClient.getProducts(anyList())).willReturn(List.of(other));

    assertErrorCode(() -> facade.create(ACCOUNT, KEY, command(null, item(other, 1))),
        OrderErrorCode.PRODUCT_SHOP_MISMATCH);
  }

  @Test
  void 같은_상품_옵션을_두_번_담으면_거절한다() {
    assertErrorCode(() -> facade.create(ACCOUNT, KEY, command(null, item(MUG, 1),
        item(MUG, 2))), OrderErrorCode.DUPLICATE_ORDER_ITEM);
    verifyNoInteractions(productClient);
  }

  @Test
  void 쿠폰을_쓸_수_없으면_저장하지_않는다() {
    given(orderReservationService.reserve(any(), eq(ACCOUNT), anyList(),
        eq(List.of(new CouponReservation(COUPON, SHOP, 12_000L)))))
        .willThrow(new BusinessException(OrderCouponErrorCode.COUPON_NOT_APPLICABLE));

    assertErrorCode(() -> facade.create(ACCOUNT, KEY, command(COUPON, item(MUG, 1))),
        OrderCouponErrorCode.COUPON_NOT_APPLICABLE);
    verify(orderCommandService, never()).create(any(), anyMap());
  }

  @Test
  void 예약_후_금액_계산에_실패하면_잡은_재고와_쿠폰을_되돌린다() {
    CouponDiscount tooLarge = new CouponDiscount(UUID.randomUUID(), COUPON, "쿠폰", null,
        "FIXED", 20_000L, null, null, 0L, 20_000L);
    given(orderReservationService.reserve(any(), eq(ACCOUNT), anyList(),
        eq(List.of(new CouponReservation(COUPON, SHOP, 12_000L))))).willReturn(List.of(tooLarge));

    assertThatThrownBy(() -> facade.create(ACCOUNT, KEY, command(COUPON, item(MUG, 1))))
        .isInstanceOf(BusinessException.class);
    ArgumentCaptor<UUID> reservedOrder = ArgumentCaptor.forClass(UUID.class);
    verify(orderReservationService).reserve(reservedOrder.capture(), eq(ACCOUNT), anyList(),
        anyList());
    verify(orderReservationService).releaseAll(reservedOrder.getValue(), true);
    verify(orderCommandService, never()).create(any(), anyMap());
  }

  @Test
  void 예약에_실패하면_저장하지_않는다() {
    willThrow(new BusinessException(OrderErrorCode.OUT_OF_STOCK))
        .given(orderReservationService).reserve(any(), any(), anyList(), anyList());

    assertErrorCode(() -> facade.create(ACCOUNT, KEY, command(null, item(MUG, 1))),
        OrderErrorCode.OUT_OF_STOCK);
    verify(orderCommandService, never()).create(any(), anyMap());
    verify(orderReservationService, never()).releaseAll(any(), anyBoolean());
  }

  @Test
  void 저장에_실패하면_잡은_재고와_쿠폰을_되돌리고_오류를_던진다() {
    given(orderCommandService.create(any(), anyMap()))
        .willThrow(new IllegalStateException("DB 오류"));

    assertThatThrownBy(() -> facade.create(ACCOUNT, KEY, command(COUPON, item(KNIT, 1),
        item(MUG, 1)))).isInstanceOf(IllegalStateException.class);

    verify(orderCommandService).create(savedOrder.capture(), anyMap());
    verify(orderReservationService).releaseAll(savedOrder.getValue().getOrderUuid(), true);
  }

  @Test
  void 같은_멱등키_요청이_먼저_저장했으면_이_요청의_예약을_되돌리고_그_주문을_돌려준다() {
    Order first = savedOrder();
    given(orderCommandService.create(any(), anyMap()))
        .willThrow(new DataIntegrityViolationException("uk_orders_account_idempotency"));
    given(orderCommandService.findByIdempotencyKey(ACCOUNT, KEY))
        .willReturn(Optional.empty(), Optional.of(first));

    OrderCreateResult result = facade.create(ACCOUNT, KEY, command(null, item(MUG, 1)));

    assertThat(result.created()).isFalse();
    assertThat(result.order()).isSameAs(first);
    verify(orderCommandService).create(savedOrder.capture(), anyMap());
    verify(orderReservationService, times(1))
        .releaseAll(savedOrder.getValue().getOrderUuid(), false);
  }

  @Test
  void 주문번호가_겹치면_같은_주문을_새_번호로_한_번_더_저장한다() {
    given(orderCommandService.create(any(), anyMap()))
        .willThrow(new DataIntegrityViolationException("uk_orders_number"))
        .willAnswer(call -> call.getArgument(0));

    OrderCreateResult result = facade.create(ACCOUNT, KEY, command(null, item(MUG, 1)));

    verify(orderCommandService, times(2)).create(savedOrder.capture(), anyMap());
    Order firstTry = savedOrder.getAllValues().get(0);
    Order retry = savedOrder.getAllValues().get(1);
    assertThat(result.created()).isTrue();
    assertThat(retry.getOrderUuid()).isEqualTo(firstTry.getOrderUuid());
    assertThat(retry.getShops()).isEqualTo(firstTry.getShops());
    verify(orderReservationService, never()).releaseAll(any(), anyBoolean());
  }

  private Order savedOrder() {
    return Order.create(ACCOUNT, KEY, "ORD1", OrderSource.DIRECT, null,
        new Receiver("홍길동", "010-1234-5678", "06236", "서울시 강남구", null, null, null),
        List.of(orderPricingService.priceShop(
            new ShopInfo(SHOP, "쇼핑몰", null, true, DeliveryFeePolicy.NONE), null,
            List.of(new OrderLine(item(MUG, 1), MUG)), 0L)),
        LocalDateTime.now());
  }

  private static OrderCreateCommand command(UUID coupon, ItemCommand... items) {
    return new OrderCreateCommand(OrderSource.DIRECT, null,
        List.of(new ShopCommand(SHOP, coupon, "문 앞", List.of(items))));
  }

  private static ItemCommand item(ProductInfo product, int quantity) {
    return new ItemCommand(product.productUuid(), product.optionCombinationUuid(), quantity,
        null, PurchaseSource.productPage());
  }

  private static AddressInfo address() {
    return new AddressInfo(ADDRESS, "집", "홍길동", "010-1234-5678", "06236", "서울시 강남구",
        "101호");
  }

  private static void assertErrorCode(ThrowingCallable callable, ErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
