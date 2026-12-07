package com.teamon5.livepick.order.presentation.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.page.PageResult;
import com.msa.common.web.exception.GlobalExceptionHandler;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.facade.SellerOrderCancelFacade;
import com.teamon5.livepick.order.application.facade.SellerOrderDeliveryFacade;
import com.teamon5.livepick.order.application.facade.SellerOrderQueryFacade;
import com.teamon5.livepick.order.application.service.OrderCancelService;
import com.teamon5.livepick.order.application.service.SellerOrderQueryService;
import com.teamon5.livepick.order.application.service.ShopPermissionService;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class SellerOrderControllerTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID SHOP = UUID.randomUUID();
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 10, 0);

  private final SellerOrderQueryService service = mock(SellerOrderQueryService.class);
  private final ShopPermissionService permissionService = mock(ShopPermissionService.class);
  private final MockMvc mockMvc =
      MockMvcBuilders.standaloneSetup(new SellerOrderController(
              new SellerOrderQueryFacade(permissionService, service),
              new SellerOrderCancelFacade(permissionService, mock(OrderCancelService.class)),
              mock(SellerOrderDeliveryFacade.class)))
          .setControllerAdvice(new GlobalExceptionHandler())
          .build();

  @Test
  void 조건을_넘기고_쇼핑몰_주문_목록은_수령인_이름만_응답한다() throws Exception {
    SellerOrder order = sellerOrder();
    when(service.getShopOrders(ACCOUNT, SHOP, OrderStatus.PAID,
        DeliveryStatus.READY_FOR_SHIPPING, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3),
        1, 10)).thenReturn(PageResult.of(List.of(order), 1, 10, 11));

    mockMvc.perform(get("/api/v1/seller/shops/{shopId}/orders", SHOP)
            .header("X-Account-Id", ACCOUNT)
            .param("orderStatus", "PAID")
            .param("deliveryStatus", "READY_FOR_SHIPPING")
            .param("from", "2026-12-01")
            .param("to", "2026-12-03")
            .param("page", "1")
            .param("size", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.content[0].orderShopId")
            .value(order.shop().getOrderShopUuid().toString()))
        .andExpect(jsonPath("$.data.content[0].orderId").value(order.orderUuid().toString()))
        .andExpect(jsonPath("$.data.content[0].orderNumber").value("ORD1"))
        .andExpect(jsonPath("$.data.content[0].deliveryStatus").value("READY_FOR_SHIPPING"))
        .andExpect(jsonPath("$.data.content[0].receiverName").value("홍길동"))
        .andExpect(jsonPath("$.data.content[0].receiverPhone").doesNotExist())
        .andExpect(jsonPath("$.data.content[0].items[0].productName").value("상품"))
        .andExpect(jsonPath("$.data.totalElements").value(11));

    verify(permissionService).validateShopAdmin(ACCOUNT, SHOP);
  }

  @Test
  void 조건이_없으면_첫_페이지를_기본_크기로_조회한다() throws Exception {
    when(service.getShopOrders(ACCOUNT, SHOP, null, null, null, null, 0, 20))
        .thenReturn(PageResult.of(List.of(), 0, 20, 0));

    mockMvc.perform(get("/api/v1/seller/shops/{shopId}/orders", SHOP)
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.content").isEmpty());

    verify(service).getShopOrders(ACCOUNT, SHOP, null, null, null, null, 0, 20);
  }

  @Test
  void 잘못된_조건이나_쇼핑몰_ID는_400으로_거절한다() throws Exception {
    mockMvc.perform(get("/api/v1/seller/shops/{shopId}/orders", SHOP)
            .header("X-Account-Id", ACCOUNT).param("size", "101"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/v1/seller/shops/{shopId}/orders", SHOP)
            .header("X-Account-Id", ACCOUNT).param("deliveryStatus", "SHIPPED"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/v1/seller/shops/{shopId}/orders", "shop-1")
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(service);
  }

  @Test
  void 쇼핑몰_주문_상세는_금액_상품_배송_정보를_응답한다() throws Exception {
    SellerOrder order = sellerOrder();
    UUID orderShopUuid = order.shop().getOrderShopUuid();
    when(service.getShopOrder(ACCOUNT, SHOP, orderShopUuid)).thenReturn(order);

    mockMvc.perform(get("/api/v1/seller/shops/{shopId}/orders/{orderShopId}", SHOP,
            orderShopUuid).header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.orderShopId").value(orderShopUuid.toString()))
        .andExpect(jsonPath("$.data.paymentAmount").value(order.shop().getPaymentAmount()))
        .andExpect(jsonPath("$.data.delivery.receiverName").value("홍길동"))
        .andExpect(jsonPath("$.data.delivery.receiverPhone").value("010-1234-5678"))
        .andExpect(jsonPath("$.data.delivery.address").value("서울"))
        .andExpect(jsonPath("$.data.delivery.addressDetail").value("101호"))
        .andExpect(jsonPath("$.data.delivery.deliveryRequest").value("문 앞"))
        .andExpect(jsonPath("$.data.delivery.addressAlias").doesNotExist())
        .andExpect(jsonPath("$.data.items[0].quantity").value(2));

    verify(permissionService).validateShopAdmin(ACCOUNT, SHOP);
  }

  @Test
  void 없거나_다른_쇼핑몰_주문이면_404로_응답한다() throws Exception {
    when(service.getShopOrder(any(), any(), any()))
        .thenThrow(new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));

    mockMvc.perform(get("/api/v1/seller/shops/{shopId}/orders/{orderShopId}", SHOP,
            UUID.randomUUID()).header("X-Account-Id", ACCOUNT))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("ORDER4040"));
  }

  @Test
  void 쇼핑몰_관리자가_아니면_403으로_응답하고_주문을_조회하지_않는다() throws Exception {
    doThrow(new BusinessException(CommonErrorCode.FORBIDDEN))
        .when(permissionService).validateShopAdmin(ACCOUNT, SHOP);

    mockMvc.perform(get("/api/v1/seller/shops/{shopId}/orders", SHOP)
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("COMMON4030"));
    mockMvc.perform(get("/api/v1/seller/shops/{shopId}/orders/{orderShopId}", SHOP,
            UUID.randomUUID()).header("X-Account-Id", ACCOUNT))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("COMMON4030"));

    verifyNoInteractions(service);
  }

  @Test
  void 로그인하지_않았으면_401로_응답한다() throws Exception {
    doThrow(new BusinessException(CommonErrorCode.UNAUTHORIZED))
        .when(permissionService).validateShopAdmin(null, SHOP);

    mockMvc.perform(get("/api/v1/seller/shops/{shopId}/orders", SHOP))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("COMMON4010"));

    verifyNoInteractions(service);
  }

  @Test
  void 권한_조회가_실패하면_502로_응답한다() throws Exception {
    doThrow(new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR))
        .when(permissionService).validateShopAdmin(ACCOUNT, SHOP);

    mockMvc.perform(get("/api/v1/seller/shops/{shopId}/orders/{orderShopId}", SHOP,
            UUID.randomUUID()).header("X-Account-Id", ACCOUNT))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("COMMON5020"));

    verifyNoInteractions(service);
  }

  private SellerOrder sellerOrder() {
    OrderItem item = OrderItem.restore(30L, UUID.randomUUID(), UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("상품", null, null, null), 10_000L,
        10_000L, 2, 0L, OrderItemStatus.PAID);
    OrderShop shop = OrderShop.restore(20L, UUID.randomUUID(), SHOP, "쇼핑몰", null, 3_000L,
        null, "문 앞", DeliveryStatus.READY_FOR_SHIPPING, List.of(item));
    return new SellerOrder(UUID.randomUUID(), "ORD1", OrderStatus.PAID,
        new Receiver("홍길동", "010-1234-5678", "06236", "서울", "101호", "집", null), NOW, NOW,
        shop);
  }
}
