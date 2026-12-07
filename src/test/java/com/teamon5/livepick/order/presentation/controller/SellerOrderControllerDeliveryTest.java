package com.teamon5.livepick.order.presentation.controller;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.web.exception.GlobalExceptionHandler;
import com.teamon5.livepick.order.application.facade.SellerOrderCancelFacade;
import com.teamon5.livepick.order.application.facade.SellerOrderDeliveryFacade;
import com.teamon5.livepick.order.application.facade.SellerOrderQueryFacade;
import com.teamon5.livepick.order.application.service.OrderDeliveryService;
import com.teamon5.livepick.order.application.service.ShopPermissionService;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Shipment;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class SellerOrderControllerDeliveryTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID SHOP = UUID.randomUUID();
  private static final UUID ORDER_SHOP = UUID.randomUUID();
  private static final LocalDateTime SHIPPED = LocalDateTime.of(2026, 12, 7, 10, 0);
  private static final String URL = "/api/v1/seller/shops/{shopId}/orders/{orderShopId}/delivery";

  private final ShopPermissionService permissionService = mock(ShopPermissionService.class);
  private final OrderDeliveryService deliveryService = mock(OrderDeliveryService.class);
  private final MockMvc mockMvc = MockMvcBuilders
      .standaloneSetup(new SellerOrderController(mock(SellerOrderQueryFacade.class),
          mock(SellerOrderCancelFacade.class),
          new SellerOrderDeliveryFacade(permissionService, deliveryService)))
      .setControllerAdvice(new GlobalExceptionHandler())
      .build();

  @Test
  void 발송하면_200으로_배송_상태와_송장을_응답한다() throws Exception {
    when(deliveryService.updateDelivery(SHOP, ORDER_SHOP, DeliveryStatus.IN_DELIVERY, "CJ",
        "1234")).thenReturn(shippedShop());

    mockMvc.perform(patch(URL, SHOP, ORDER_SHOP)
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"deliveryStatus\":\"IN_DELIVERY\",\"courierCompany\":\"CJ\","
                + "\"trackingNumber\":\"1234\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.orderShopId").value(ORDER_SHOP.toString()))
        .andExpect(jsonPath("$.data.deliveryStatus").value("IN_DELIVERY"))
        .andExpect(jsonPath("$.data.courierCompany").value("CJ"))
        .andExpect(jsonPath("$.data.trackingNumber").value("1234"))
        .andExpect(jsonPath("$.data.shippedAt").exists())
        .andExpect(jsonPath("$.data.deliveredAt").doesNotExist());
  }

  @Test
  void 상태가_없거나_형식이_틀리거나_길이를_넘으면_400으로_거절한다() throws Exception {
    for (String body : List.of("{}", "{\"deliveryStatus\":\"SHIPPED\"}",
        "{\"deliveryStatus\":\"IN_DELIVERY\",\"courierCompany\":\"" + "C".repeat(51)
            + "\",\"trackingNumber\":\"1\"}",
        "{\"deliveryStatus\":\"IN_DELIVERY\",\"courierCompany\":\"CJ\",\"trackingNumber\":\""
            + "1".repeat(101) + "\"}")) {
      mockMvc.perform(patch(URL, SHOP, ORDER_SHOP)
              .header("X-Account-Id", ACCOUNT)
              .contentType(MediaType.APPLICATION_JSON)
              .content(body))
          .andExpect(status().isBadRequest());
    }

    verifyNoInteractions(permissionService, deliveryService);
  }

  @Test
  void 쇼핑몰_관리자가_아니면_403으로_응답하고_배송을_바꾸지_않는다() throws Exception {
    doThrow(new BusinessException(CommonErrorCode.FORBIDDEN))
        .when(permissionService).validateShopAdmin(ACCOUNT, SHOP);

    mockMvc.perform(patch(URL, SHOP, ORDER_SHOP)
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"deliveryStatus\":\"DELIVERED\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("COMMON4030"));

    verifyNoInteractions(deliveryService);
  }

  @Test
  void 도메인_규칙_위반은_코드대로_응답한다() throws Exception {
    when(deliveryService.updateDelivery(SHOP, ORDER_SHOP, DeliveryStatus.DELIVERED, null, null))
        .thenThrow(new BusinessException(OrderErrorCode.INVALID_DELIVERY_STATUS_TRANSITION));
    when(deliveryService.updateDelivery(SHOP, ORDER_SHOP, DeliveryStatus.RETURNED, null, null))
        .thenThrow(new BusinessException(OrderErrorCode.UNSUPPORTED_DELIVERY_STATUS));

    mockMvc.perform(patch(URL, SHOP, ORDER_SHOP)
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"deliveryStatus\":\"DELIVERED\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ORDER4098"));
    mockMvc.perform(patch(URL, SHOP, ORDER_SHOP)
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"deliveryStatus\":\"RETURNED\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("ORDER40018"));
  }

  private static OrderShop shippedShop() {
    OrderItem item = OrderItem.restore(30L, UUID.randomUUID(), UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("머그", null, null, null), 10_000L,
        10_000L, 1, 0L, OrderItemStatus.PAID);
    return OrderShop.restore(20L, ORDER_SHOP, SHOP, "쇼핑몰", null, 3_000L, null, null,
        DeliveryStatus.IN_DELIVERY, new Shipment("CJ", "1234", SHIPPED, null), List.of(item));
  }
}
