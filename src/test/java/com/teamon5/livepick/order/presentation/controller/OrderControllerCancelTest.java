package com.teamon5.livepick.order.presentation.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.msa.common.core.error.BusinessException;
import com.msa.common.web.exception.GlobalExceptionHandler;
import com.teamon5.livepick.order.application.dto.OrderCancelResult;
import com.teamon5.livepick.order.application.facade.OrderCreateFacade;
import com.teamon5.livepick.order.application.service.OrderCancelService;
import com.teamon5.livepick.order.application.service.OrderCompleteService;
import com.teamon5.livepick.order.application.service.OrderQueryService;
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

class OrderControllerCancelTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 10, 0);

  private final OrderCancelService cancelService = mock(OrderCancelService.class);
  private final MockMvc mockMvc = MockMvcBuilders
      .standaloneSetup(new OrderController(mock(OrderQueryService.class),
          mock(OrderCreateFacade.class), cancelService, mock(OrderCompleteService.class)))
      .setControllerAdvice(new GlobalExceptionHandler())
      .build();

  @Test
  void 취소_요청을_받으면_200으로_요청_상태와_환불_요청_금액을_응답한다() throws Exception {
    Order order = cancelRequestedOrder();
    when(cancelService.requestCancel(ACCOUNT, order.getOrderUuid(), "단순 변심"))
        .thenReturn(new OrderCancelResult(order, 13_000L));

    mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", order.getOrderUuid())
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"reasonDetail\":\"단순 변심\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.orderId").value(order.getOrderUuid().toString()))
        .andExpect(jsonPath("$.data.status").value("CANCEL_REQUESTED"))
        .andExpect(jsonPath("$.data.cancelRequestId")
            .value(order.getCancelRequestUuid().toString()))
        .andExpect(jsonPath("$.data.refundAmount").value(13_000));
  }

  @Test
  void 본문_없이_요청하면_사유_없이_넘긴다() throws Exception {
    Order order = cancelRequestedOrder();
    when(cancelService.requestCancel(eq(ACCOUNT), eq(order.getOrderUuid()), isNull()))
        .thenReturn(new OrderCancelResult(order, 0L));

    mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", order.getOrderUuid())
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk());

    verify(cancelService).requestCancel(ACCOUNT, order.getOrderUuid(), null);
  }

  @Test
  void 사유가_500자를_넘으면_400으로_거절한다() throws Exception {
    mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", UUID.randomUUID())
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"reasonDetail\":\"" + "가".repeat(501) + "\"}"))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(cancelService);
  }

  @Test
  void 이미_취소_요청_중이면_409로_응답한다() throws Exception {
    when(cancelService.requestCancel(eq(ACCOUNT), any(), any()))
        .thenThrow(new BusinessException(OrderErrorCode.CANCEL_ALREADY_REQUESTED));

    mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", UUID.randomUUID())
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ORDER4095"));
  }

  private static Order cancelRequestedOrder() {
    OrderItem item = OrderItem.restore(30L, UUID.randomUUID(), UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("머그", null, null, null), 10_000L,
        10_000L, 1, 0L, OrderItemStatus.CANCEL_REQUESTED);
    OrderShop shop = OrderShop.restore(20L, UUID.randomUUID(), UUID.randomUUID(), "쇼핑몰", null,
        3_000L, null, null, DeliveryStatus.READY_FOR_SHIPPING, List.of(item));
    return Order.restore(10L, UUID.randomUUID(), "ORD1", ACCOUNT, "idem", OrderSource.DIRECT,
        OrderStatus.CANCEL_REQUESTED, OrderStatus.PAID, UUID.randomUUID(), null, 0L, null,
        new Receiver("홍길동", "010-1234-5678", "06236", "서울시", null, null, null),
        List.of(shop), NOW, NOW, null, 0L);
  }
}
