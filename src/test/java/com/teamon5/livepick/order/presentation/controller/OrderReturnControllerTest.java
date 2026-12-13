package com.teamon5.livepick.order.presentation.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.msa.common.core.error.BusinessException;
import com.msa.common.web.exception.GlobalExceptionHandler;
import com.teamon5.livepick.order.application.dto.OrderReturnCommand;
import com.teamon5.livepick.order.application.service.OrderReturnService;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.PickupMethod;
import com.teamon5.livepick.order.domain.enums.ReturnReason;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderReturn;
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

class OrderReturnControllerTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 12, 10, 0);

  private final OrderReturnService returnService = mock(OrderReturnService.class);
  private final MockMvc mockMvc = MockMvcBuilders
      .standaloneSetup(new OrderReturnController(returnService))
      .setControllerAdvice(new GlobalExceptionHandler())
      .build();

  @Test
  void 반품을_신청하면_201로_신청_내용을_응답한다() throws Exception {
    OrderReturn orderReturn = orderReturn();
    when(returnService.requestReturn(eq(ACCOUNT), eq(orderReturn.getOrderUuid()),
        eq(new OrderReturnCommand(orderReturn.getOrderShopUuid(), ReturnReason.CHANGE_OF_MIND,
            "색상이 달라요", PickupMethod.COURIER_PICKUP, null)))).thenReturn(orderReturn);

    mockMvc.perform(post("/api/v1/orders/{orderId}/returns", orderReturn.getOrderUuid())
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"orderShopId": "%s", "reasonCode": "CHANGE_OF_MIND",
                 "reasonDetail": "색상이 달라요", "pickupMethod": "COURIER_PICKUP"}
                """.formatted(orderReturn.getOrderShopUuid())))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.returnId").value(orderReturn.getReturnUuid().toString()))
        .andExpect(jsonPath("$.data.status").value("REQUESTED"))
        .andExpect(jsonPath("$.data.buyerFault").value(true))
        .andExpect(jsonPath("$.data.returnFee").value(6000))
        .andExpect(jsonPath("$.data.requestedAt").value("2026-12-12T10:00:00"));
  }

  @Test
  void 사유나_회수_방법이_없으면_400으로_응답한다() throws Exception {
    mockMvc.perform(post("/api/v1/orders/{orderId}/returns", UUID.randomUUID())
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"orderShopId\": \"%s\"}".formatted(UUID.randomUUID())))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(returnService);
  }

  @Test
  void 반품할_수_없는_주문이면_409로_응답한다() throws Exception {
    when(returnService.requestReturn(eq(ACCOUNT), any(), any()))
        .thenThrow(new BusinessException(OrderErrorCode.RETURN_NOT_AVAILABLE));

    mockMvc.perform(post("/api/v1/orders/{orderId}/returns", UUID.randomUUID())
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"orderShopId": "%s", "reasonCode": "DAMAGED", "pickupMethod": "SELF_SEND"}
                """.formatted(UUID.randomUUID())))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ORDER40911"));
  }

  @Test
  void 반품_신청을_조회한다() throws Exception {
    OrderReturn orderReturn = orderReturn();
    when(returnService.getReturn(ACCOUNT, orderReturn.getOrderUuid(),
        orderReturn.getReturnUuid())).thenReturn(orderReturn);

    mockMvc.perform(get("/api/v1/orders/{orderId}/returns/{returnId}",
            orderReturn.getOrderUuid(), orderReturn.getReturnUuid())
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.reasonCode").value("CHANGE_OF_MIND"))
        .andExpect(jsonPath("$.data.pickupMethod").value("COURIER_PICKUP"));
  }

  @Test
  void 주문의_반품_신청_목록을_조회한다() throws Exception {
    OrderReturn orderReturn = orderReturn();
    when(returnService.getReturns(ACCOUNT, orderReturn.getOrderUuid()))
        .thenReturn(List.of(orderReturn));

    mockMvc.perform(get("/api/v1/orders/{orderId}/returns", orderReturn.getOrderUuid())
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].returnId").value(orderReturn.getReturnUuid().toString()))
        .andExpect(jsonPath("$.data[0].status").value("REQUESTED"));
  }

  private static OrderReturn orderReturn() {
    OrderItem item = OrderItem.create(UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("머그", null, null, null), 10_000L,
        10_000L, 1, 0L);
    OrderShop shop = OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, 3_000L, null, null,
        List.of(item));
    Order order = Order.create(ACCOUNT, "key", "ORD1", OrderSource.DIRECT, null,
        new Receiver("홍길동", "010-1234-5678", "06236", "서울시", null, null, null),
        List.of(shop), NOW);
    return OrderReturn.create(order, shop, ReturnReason.CHANGE_OF_MIND, "색상이 달라요",
        PickupMethod.COURIER_PICKUP, null, NOW);
  }
}
