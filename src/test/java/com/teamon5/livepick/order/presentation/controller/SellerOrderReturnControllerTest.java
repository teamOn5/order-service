package com.teamon5.livepick.order.presentation.controller;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.web.exception.GlobalExceptionHandler;
import com.teamon5.livepick.order.application.facade.SellerOrderReturnFacade;
import com.teamon5.livepick.order.application.service.OrderReturnService;
import com.teamon5.livepick.order.application.service.ShopPermissionService;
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

class SellerOrderReturnControllerTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID SHOP = UUID.randomUUID();
  private static final UUID ORDER_SHOP = UUID.randomUUID();
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 12, 10, 0);
  private static final String URL = "/api/v1/seller/shops/{shopId}/orders/{orderShopId}/return";

  private final ShopPermissionService permissionService = mock(ShopPermissionService.class);
  private final OrderReturnService returnService = mock(OrderReturnService.class);
  private final MockMvc mockMvc = MockMvcBuilders
      .standaloneSetup(new SellerOrderReturnController(
          new SellerOrderReturnFacade(permissionService, returnService)))
      .setControllerAdvice(new GlobalExceptionHandler())
      .build();

  @Test
  void 승인하면_200으로_승인된_반품을_응답한다() throws Exception {
    OrderReturn orderReturn = orderReturn();
    orderReturn.approve(NOW);
    when(returnService.approveReturn(SHOP, ORDER_SHOP)).thenReturn(orderReturn);

    mockMvc.perform(post(URL + "/approve", SHOP, ORDER_SHOP).header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("APPROVED"))
        .andExpect(jsonPath("$.data.decidedAt").value("2026-12-12T10:00:00"));
  }

  @Test
  void 거절하면_200으로_거절_사유를_응답한다() throws Exception {
    OrderReturn orderReturn = orderReturn();
    orderReturn.reject("사용 흔적", NOW);
    when(returnService.rejectReturn(SHOP, ORDER_SHOP, "사용 흔적")).thenReturn(orderReturn);

    mockMvc.perform(post(URL + "/reject", SHOP, ORDER_SHOP)
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"rejectReason\":\"사용 흔적\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("REJECTED"))
        .andExpect(jsonPath("$.data.rejectReason").value("사용 흔적"));
  }

  @Test
  void 거절_사유가_없거나_비었거나_255자를_넘으면_400으로_거절한다() throws Exception {
    for (String body : List.of("{}", "{\"rejectReason\":\"  \"}",
        "{\"rejectReason\":\"" + "가".repeat(256) + "\"}")) {
      mockMvc.perform(post(URL + "/reject", SHOP, ORDER_SHOP)
              .header("X-Account-Id", ACCOUNT)
              .contentType(MediaType.APPLICATION_JSON)
              .content(body))
          .andExpect(status().isBadRequest());
    }

    verifyNoInteractions(returnService);
  }

  @Test
  void 쇼핑몰_관리자가_아니면_403으로_거절하고_반품을_처리하지_않는다() throws Exception {
    doThrow(new BusinessException(CommonErrorCode.FORBIDDEN))
        .when(permissionService).validateShopAdmin(ACCOUNT, SHOP);

    mockMvc.perform(post(URL + "/approve", SHOP, ORDER_SHOP).header("X-Account-Id", ACCOUNT))
        .andExpect(status().isForbidden());

    verifyNoInteractions(returnService);
  }

  @Test
  void 처리할_수_없는_반품_상태면_409로_응답한다() throws Exception {
    when(returnService.approveReturn(SHOP, ORDER_SHOP))
        .thenThrow(new BusinessException(OrderErrorCode.INVALID_RETURN_STATUS_TRANSITION));

    mockMvc.perform(post(URL + "/approve", SHOP, ORDER_SHOP).header("X-Account-Id", ACCOUNT))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ORDER40913"));
  }

  @Test
  void 반품_신청을_조회하면_사유와_상태를_응답한다() throws Exception {
    when(returnService.getSellerReturn(SHOP, ORDER_SHOP)).thenReturn(orderReturn());

    mockMvc.perform(get(URL, SHOP, ORDER_SHOP).header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.reasonCode").value("DEFECT_SELLER"))
        .andExpect(jsonPath("$.data.status").value("REQUESTED"));
  }

  @Test
  void 쇼핑몰_관리자가_아니면_반품을_조회할_수_없다() throws Exception {
    doThrow(new BusinessException(CommonErrorCode.FORBIDDEN))
        .when(permissionService).validateShopAdmin(ACCOUNT, SHOP);

    mockMvc.perform(get(URL, SHOP, ORDER_SHOP).header("X-Account-Id", ACCOUNT))
        .andExpect(status().isForbidden());

    verifyNoInteractions(returnService);
  }

  private static OrderReturn orderReturn() {
    OrderItem item = OrderItem.create(UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("머그", null, null, null), 10_000L,
        10_000L, 1, 0L);
    OrderShop shop = OrderShop.create(SHOP, "쇼핑몰", null, 3_000L, null, null, List.of(item));
    Order order = Order.create(ACCOUNT, "key", "ORD1", OrderSource.DIRECT, null,
        new Receiver("홍길동", "010-1234-5678", "06236", "서울시", null, null, null),
        List.of(shop), NOW);
    return OrderReturn.create(order, shop, ReturnReason.DEFECT_SELLER, null,
        PickupMethod.COURIER_PICKUP, null, NOW);
  }
}
