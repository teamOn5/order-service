package com.teamon5.livepick.order.presentation.controller;

import static org.mockito.ArgumentMatchers.any;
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
import com.teamon5.livepick.order.application.dto.AppliedCoupon;
import com.teamon5.livepick.order.application.dto.OrderDetail;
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
import com.teamon5.livepick.order.domain.model.Shipment;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class OrderControllerTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 10, 0);

  private final OrderQueryService service = mock(OrderQueryService.class);
  private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new OrderController(service,
      mock(OrderCreateFacade.class), mock(OrderCancelService.class),
      mock(OrderCompleteService.class)))
      .setControllerAdvice(new GlobalExceptionHandler())
      .build();

  @Test
  void 헤더와_쿼리를_조회_조건으로_넘기고_주문_목록을_쇼핑몰과_상품까지_응답한다() throws Exception {
    Order order = order();
    when(service.getMyOrders(ACCOUNT, OrderStatus.PAID, LocalDate.of(2026, 12, 1),
        LocalDate.of(2026, 12, 3), 1, 10)).thenReturn(PageResult.of(List.of(order), 1, 10, 11));

    mockMvc.perform(get("/api/v1/orders")
            .header("X-Account-Id", ACCOUNT)
            .param("status", "PAID")
            .param("from", "2026-12-01")
            .param("to", "2026-12-03")
            .param("page", "1")
            .param("size", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.content[0].orderId").value(order.getOrderUuid().toString()))
        .andExpect(jsonPath("$.data.content[0].orderNumber").value("ORD1"))
        .andExpect(jsonPath("$.data.content[0].shops[0].shopName").value("쇼핑몰"))
        .andExpect(jsonPath("$.data.content[0].shops[0].items[0].productName").value("상품"))
        .andExpect(jsonPath("$.data.content[0].shops[0].items[0].quantity").value(2))
        .andExpect(jsonPath("$.data.content[0].shops[0].id").doesNotExist())
        .andExpect(jsonPath("$.data.totalElements").value(11))
        .andExpect(jsonPath("$.data.hasNext").value(false));
  }

  @Test
  void 조건이_없으면_첫_페이지를_기본_크기로_조회한다() throws Exception {
    when(service.getMyOrders(ACCOUNT, null, null, null, 0, 20))
        .thenReturn(PageResult.of(List.of(), 0, 20, 0));

    mockMvc.perform(get("/api/v1/orders").header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.content").isEmpty());

    verify(service).getMyOrders(ACCOUNT, null, null, null, 0, 20);
  }

  @Test
  void 페이지_크기가_최대를_넘거나_날짜_형식이_틀리면_400으로_거절한다() throws Exception {
    mockMvc.perform(get("/api/v1/orders").header("X-Account-Id", ACCOUNT).param("size", "101"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/v1/orders").header("X-Account-Id", ACCOUNT).param("page", "-1"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/v1/orders").header("X-Account-Id", ACCOUNT)
            .param("from", "2026/12/01"))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(service);
  }

  @Test
  void 주문_상세는_금액_배송지_쇼핑몰_쿠폰을_응답한다() throws Exception {
    Order order = order();
    UUID orderShopUuid = order.getShops().get(0).getOrderShopUuid();
    when(service.getMyOrder(ACCOUNT, order.getOrderUuid())).thenReturn(new OrderDetail(order,
        List.of(new AppliedCoupon(orderShopUuid, "쇼핑몰 쿠폰", "SELLER", "FIXED", 500L, null,
            null, 0L, 500L))));

    mockMvc.perform(get("/api/v1/orders/{orderId}", order.getOrderUuid())
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.orderId").value(order.getOrderUuid().toString()))
        .andExpect(jsonPath("$.data.status").value("CREATED"))
        .andExpect(jsonPath("$.data.finalPaymentAmount").value(order.getFinalPaymentAmount()))
        .andExpect(jsonPath("$.data.receiver.name").value("홍길동"))
        .andExpect(jsonPath("$.data.shops[0].orderShopId").value(orderShopUuid.toString()))
        .andExpect(jsonPath("$.data.shops[0].items[0].productName").value("상품"))
        .andExpect(jsonPath("$.data.coupons[0].orderShopId").value(orderShopUuid.toString()))
        .andExpect(jsonPath("$.data.coupons[0].fixedDiscountAmount").value(500))
        .andExpect(jsonPath("$.data.coupons[0].discountAmount").value(500))
        .andExpect(jsonPath("$.data.shops[0].courierCompany").doesNotExist())
        .andExpect(jsonPath("$.data.shops[0].shippedAt").doesNotExist());
  }

  @Test
  void 발송한_주문은_택배사_송장번호_발송_배송완료_시각을_응답한다() throws Exception {
    Order order = order(DeliveryStatus.DELIVERED, new Shipment("CJ", "123456789012",
        NOW.plusDays(1), NOW.plusDays(2)));
    when(service.getMyOrder(ACCOUNT, order.getOrderUuid()))
        .thenReturn(new OrderDetail(order, List.of()));

    mockMvc.perform(get("/api/v1/orders/{orderId}", order.getOrderUuid())
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.shops[0].deliveryStatus").value("DELIVERED"))
        .andExpect(jsonPath("$.data.shops[0].courierCompany").value("CJ"))
        .andExpect(jsonPath("$.data.shops[0].trackingNumber").value("123456789012"))
        .andExpect(jsonPath("$.data.shops[0].shippedAt").value("2026-12-05T10:00:00"))
        .andExpect(jsonPath("$.data.shops[0].deliveredAt").value("2026-12-06T10:00:00"));
  }

  @Test
  void 주문이_없거나_남의_주문이면_404로_응답한다() throws Exception {
    when(service.getMyOrder(any(), any()))
        .thenThrow(new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));

    mockMvc.perform(get("/api/v1/orders/{orderId}", UUID.randomUUID())
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("ORDER4040"));
  }

  @Test
  void 주문_ID가_UUID가_아니면_400으로_거절한다() throws Exception {
    mockMvc.perform(get("/api/v1/orders/{orderId}", "123").header("X-Account-Id", ACCOUNT))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(service);
  }

  private Order order() {
    return order(DeliveryStatus.BEFORE_PAYMENT, Shipment.NONE);
  }

  private Order order(DeliveryStatus deliveryStatus, Shipment shipment) {
    OrderItem item = OrderItem.restore(30L, UUID.randomUUID(), UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("상품", null, null, null), 10_000L,
        10_000L, 2, 0L, OrderItemStatus.ORDERED);
    OrderShop shop = OrderShop.restore(20L, UUID.randomUUID(), UUID.randomUUID(), "쇼핑몰", null,
        0L, null, null, deliveryStatus, shipment, List.of(item));
    return Order.restore(10L, UUID.randomUUID(), "ORD1", ACCOUNT, "idem", OrderSource.DIRECT,
        OrderStatus.CREATED, null, null, null, 0L, null,
        new Receiver("홍길동", "010", "06236", "서울", null, null, null), List.of(shop), NOW,
        null, null, 0L);
  }
}
