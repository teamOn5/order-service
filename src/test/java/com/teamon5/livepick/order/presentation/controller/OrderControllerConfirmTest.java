package com.teamon5.livepick.order.presentation.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.msa.common.core.error.BusinessException;
import com.msa.common.web.exception.GlobalExceptionHandler;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class OrderControllerConfirmTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 10, 0);

  private final OrderCompleteService completeService = mock(OrderCompleteService.class);
  private final MockMvc mockMvc = MockMvcBuilders
      .standaloneSetup(new OrderController(mock(OrderQueryService.class),
          mock(OrderCreateFacade.class), mock(OrderCancelService.class), completeService))
      .setControllerAdvice(new GlobalExceptionHandler())
      .build();

  @Test
  void 구매_확정하면_200으로_확정_상태와_확정_시각을_응답한다() throws Exception {
    Order order = completedOrder();
    when(completeService.confirm(ACCOUNT, order.getOrderUuid())).thenReturn(order);

    mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", order.getOrderUuid())
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.orderId").value(order.getOrderUuid().toString()))
        .andExpect(jsonPath("$.data.status").value("COMPLETED"))
        .andExpect(jsonPath("$.data.completedAt").value("2026-12-10T10:00:00"));
  }

  @Test
  void 배송이_끝나지_않았으면_409로_응답한다() throws Exception {
    when(completeService.confirm(eq(ACCOUNT), any()))
        .thenThrow(new BusinessException(OrderErrorCode.DELIVERY_NOT_COMPLETED));

    mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", UUID.randomUUID())
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ORDER40910"));
  }

  private static Order completedOrder() {
    OrderItem item = OrderItem.restore(30L, UUID.randomUUID(), UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("머그", null, null, null), 10_000L,
        10_000L, 1, 0L, OrderItemStatus.PAID);
    OrderShop shop = OrderShop.restore(20L, UUID.randomUUID(), UUID.randomUUID(), "쇼핑몰", null,
        3_000L, null, null, DeliveryStatus.DELIVERED, List.of(item));
    return Order.restore(10L, UUID.randomUUID(), "ORD1", ACCOUNT, "idem", OrderSource.DIRECT,
        OrderStatus.COMPLETED, null, null, null, 0L, null,
        new Receiver("홍길동", "010-1234-5678", "06236", "서울시", null, null, null),
        List.of(shop), NOW.minusDays(9), NOW.minusDays(9), null, NOW, 0L);
  }
}
