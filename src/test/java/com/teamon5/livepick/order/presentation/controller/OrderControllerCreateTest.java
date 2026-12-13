package com.teamon5.livepick.order.presentation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.msa.common.core.error.BusinessException;
import com.msa.common.web.exception.GlobalExceptionHandler;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand.ItemCommand;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand;
import com.teamon5.livepick.order.application.dto.OrderCreateResult;
import com.teamon5.livepick.order.application.facade.OrderCreateFacade;
import com.teamon5.livepick.order.application.service.OrderCancelService;
import com.teamon5.livepick.order.application.service.OrderCompleteService;
import com.teamon5.livepick.order.application.service.OrderQueryService;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.enums.PurchaseChannel;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class OrderControllerCreateTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID SHOP = UUID.randomUUID();
  private static final UUID PRODUCT = UUID.randomUUID();
  private static final UUID COUPON = UUID.randomUUID();
  private static final String KEY = "idem-1";

  private final OrderCreateFacade facade = mock(OrderCreateFacade.class);
  private final MockMvc mockMvc = MockMvcBuilders
      .standaloneSetup(new OrderController(mock(OrderQueryService.class), facade,
          mock(OrderCancelService.class), mock(OrderCompleteService.class)))
      .setControllerAdvice(new GlobalExceptionHandler())
      .build();

  @Test
  void 새로_만든_주문은_201로_금액과_함께_응답하고_요청을_명령으로_넘긴다() throws Exception {
    Order order = order();
    when(facade.create(eq(ACCOUNT), eq(KEY), any()))
        .thenReturn(new OrderCreateResult(order, true));

    perform(KEY, body("{\"productId\":\"" + PRODUCT + "\",\"quantity\":2}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.orderId").value(order.getOrderUuid().toString()))
        .andExpect(jsonPath("$.data.orderNumber").value("ORD1"))
        .andExpect(jsonPath("$.data.status").value("CREATED"))
        .andExpect(jsonPath("$.data.finalPaymentAmount").value(order.getFinalPaymentAmount()));

    ArgumentCaptor<OrderCreateCommand> command = ArgumentCaptor.forClass(OrderCreateCommand.class);
    verify(facade).create(eq(ACCOUNT), eq(KEY), command.capture());
    assertThat(command.getValue().orderSource()).isEqualTo(OrderSource.DIRECT);
    assertThat(command.getValue().shops().get(0).shopUuid()).isEqualTo(SHOP);
    assertThat(command.getValue().shops().get(0).userCouponUuid()).isEqualTo(COUPON);
    assertThat(command.getValue().shops().get(0).items()).containsExactly(
        new ItemCommand(PRODUCT, null, 2, null, PurchaseSource.productPage()));
  }

  @Test
  void 라이브_구매는_콘텐츠_정보를_구매_경로로_넘긴다() throws Exception {
    UUID live = UUID.randomUUID();
    when(facade.create(eq(ACCOUNT), eq(KEY), any()))
        .thenReturn(new OrderCreateResult(order(), true));

    perform(KEY, body("{\"productId\":\"" + PRODUCT + "\",\"quantity\":1,"
        + "\"purchaseChannel\":\"LIVE\",\"contentId\":\"" + live + "\","
        + "\"contentTitle\":\"겨울 니트 라이브\"}"))
        .andExpect(status().isCreated());

    ArgumentCaptor<OrderCreateCommand> command = ArgumentCaptor.forClass(OrderCreateCommand.class);
    verify(facade).create(eq(ACCOUNT), eq(KEY), command.capture());
    assertThat(command.getValue().shops().get(0).items().get(0).purchaseSource())
        .isEqualTo(new PurchaseSource(PurchaseChannel.LIVE, live, "겨울 니트 라이브"));
  }

  @Test
  void 같은_멱등키로_이미_만든_주문이면_200으로_그_주문을_응답한다() throws Exception {
    Order order = order();
    when(facade.create(eq(ACCOUNT), eq(KEY), any()))
        .thenReturn(new OrderCreateResult(order, false));

    perform(KEY, body("{\"productId\":\"" + PRODUCT + "\",\"quantity\":1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.orderId").value(order.getOrderUuid().toString()));
  }

  @Test
  void Idempotency_Key가_없으면_null로_넘겨_400으로_응답한다() throws Exception {
    when(facade.create(eq(ACCOUNT), eq(null), any()))
        .thenThrow(new BusinessException(OrderErrorCode.INVALID_IDEMPOTENCY_KEY));

    perform(null, body("{\"productId\":\"" + PRODUCT + "\",\"quantity\":1}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("ORDER4009"));
  }

  @Test
  void 상품이_없거나_수량이_1_미만이면_400으로_거절한다() throws Exception {
    perform(KEY, "{\"orderSource\":\"DIRECT\",\"shops\":[]}")
        .andExpect(status().isBadRequest());
    perform(KEY, body("{\"productId\":\"" + PRODUCT + "\",\"quantity\":0}"))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(facade);
  }

  @Test
  void 재고가_부족하면_409로_응답한다() throws Exception {
    when(facade.create(eq(ACCOUNT), eq(KEY), any()))
        .thenThrow(new BusinessException(OrderErrorCode.OUT_OF_STOCK));

    perform(KEY, body("{\"productId\":\"" + PRODUCT + "\",\"quantity\":1}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ORDER4092"));
  }

  private ResultActions perform(String key, String json) throws Exception {
    var request = post("/api/v1/orders")
        .header("X-Account-Id", ACCOUNT)
        .contentType(MediaType.APPLICATION_JSON)
        .content(json);
    if (key != null) {
      request.header("Idempotency-Key", key);
    }
    return mockMvc.perform(request);
  }

  private static String body(String item) {
    return "{\"orderSource\":\"DIRECT\",\"shops\":[{\"shopId\":\"" + SHOP + "\","
        + "\"userCouponId\":\"" + COUPON + "\",\"items\":[" + item + "]}]}";
  }

  private static Order order() {
    OrderItem item = OrderItem.restore(30L, UUID.randomUUID(), PRODUCT, null, null,
        PurchaseSource.productPage(), new ProductSnapshot("상품", null, null, null), 10_000L,
        10_000L, 2, 0L, OrderItemStatus.ORDERED);
    OrderShop shop = OrderShop.restore(20L, UUID.randomUUID(), SHOP, "쇼핑몰", null, 3_000L,
        null, null, DeliveryStatus.BEFORE_PAYMENT, List.of(item));
    return Order.restore(10L, UUID.randomUUID(), "ORD1", ACCOUNT, KEY, OrderSource.DIRECT,
        OrderStatus.CREATED, null, null, null, 0L, null,
        new Receiver("홍길동", "010", "06236", "서울", null, null, null), List.of(shop),
        LocalDateTime.of(2026, 12, 4, 10, 0), null, null, 0L);
  }
}
