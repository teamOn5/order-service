package com.teamon5.livepick.order.presentation.controller;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.web.exception.GlobalExceptionHandler;
import com.teamon5.livepick.order.application.dto.OrderCancelResult;
import com.teamon5.livepick.order.application.facade.SellerOrderCancelFacade;
import com.teamon5.livepick.order.application.facade.SellerOrderDeliveryFacade;
import com.teamon5.livepick.order.application.facade.SellerOrderQueryFacade;
import com.teamon5.livepick.order.application.service.OrderCancelService;
import com.teamon5.livepick.order.application.service.ShopPermissionService;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class SellerOrderControllerCancelTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID SHOP = UUID.randomUUID();
  private static final UUID ORDER_SHOP = UUID.randomUUID();
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 10, 0);
  private static final String URL = "/api/v1/seller/shops/{shopId}/orders/{orderShopId}/cancel";

  private final ShopPermissionService permissionService = mock(ShopPermissionService.class);
  private final OrderCancelService cancelService = mock(OrderCancelService.class);
  private final MockMvc mockMvc = MockMvcBuilders
      .standaloneSetup(new SellerOrderController(mock(SellerOrderQueryFacade.class),
          new SellerOrderCancelFacade(permissionService, cancelService),
          mock(SellerOrderDeliveryFacade.class)))
      .setControllerAdvice(new GlobalExceptionHandler())
      .build();

  @Test
  void 취소_요청을_받으면_200으로_요청_상태와_환불_요청_금액을_응답한다() throws Exception {
    Order order = cancelRequestedOrder();
    when(cancelService.requestSellerCancel(SHOP, ORDER_SHOP, "재고 소진"))
        .thenReturn(new OrderCancelResult(order, 13_000L));

    mockMvc.perform(post(URL, SHOP, ORDER_SHOP)
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"reasonDetail\":\"재고 소진\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.orderId").value(order.getOrderUuid().toString()))
        .andExpect(jsonPath("$.data.orderShopId").value(ORDER_SHOP.toString()))
        .andExpect(jsonPath("$.data.status").value("CANCEL_REQUESTED"))
        .andExpect(jsonPath("$.data.cancelRequestId")
            .value(order.getCancelRequestUuid().toString()))
        .andExpect(jsonPath("$.data.refundAmount").value(13_000));
  }

  @Test
  void 사유가_없거나_비었거나_500자를_넘으면_400으로_거절한다() throws Exception {
    for (String body : List.of("{}", "{\"reasonDetail\":\"  \"}",
        "{\"reasonDetail\":\"" + "가".repeat(501) + "\"}")) {
      mockMvc.perform(post(URL, SHOP, ORDER_SHOP)
              .header("X-Account-Id", ACCOUNT)
              .contentType(MediaType.APPLICATION_JSON)
              .content(body))
          .andExpect(status().isBadRequest());
    }
    mockMvc.perform(post(URL, SHOP, ORDER_SHOP).header("X-Account-Id", ACCOUNT))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(permissionService, cancelService);
  }

  @Test
  void 쇼핑몰_관리자가_아니면_403으로_응답하고_취소하지_않는다() throws Exception {
    doThrow(new BusinessException(CommonErrorCode.FORBIDDEN))
        .when(permissionService).validateShopAdmin(ACCOUNT, SHOP);

    mockMvc.perform(post(URL, SHOP, ORDER_SHOP)
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"reasonDetail\":\"재고 소진\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("COMMON4030"));

    verifyNoInteractions(cancelService);
  }

  @Test
  void 여러_쇼핑몰_주문이면_409로_응답한다() throws Exception {
    when(cancelService.requestSellerCancel(SHOP, ORDER_SHOP, "재고 소진"))
        .thenThrow(new BusinessException(OrderErrorCode.MULTI_SHOP_ORDER_CANCEL_NOT_SUPPORTED));

    mockMvc.perform(post(URL, SHOP, ORDER_SHOP)
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"reasonDetail\":\"재고 소진\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ORDER4097"));
  }

  private static Order cancelRequestedOrder() {
    OrderItem item = OrderItem.restore(30L, UUID.randomUUID(), UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("머그", null, null, null), 10_000L,
        10_000L, 1, 0L, OrderItemStatus.CANCEL_REQUESTED);
    OrderShop shop = OrderShop.restore(20L, ORDER_SHOP, SHOP, "쇼핑몰", null, 3_000L, null, null,
        DeliveryStatus.READY_FOR_SHIPPING, List.of(item));
    return Order.restore(10L, UUID.randomUUID(), "ORD1", UUID.randomUUID(), "idem",
        OrderSource.DIRECT, OrderStatus.CANCEL_REQUESTED, OrderStatus.PAID, UUID.randomUUID(), null,
        0L, null, new Receiver("홍길동", "010-1234-5678", "06236", "서울시", null, null, null),
        List.of(shop), NOW, NOW, null, 0L);
  }
}
