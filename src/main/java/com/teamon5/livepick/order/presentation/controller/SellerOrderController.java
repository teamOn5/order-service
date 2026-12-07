package com.teamon5.livepick.order.presentation.controller;

import com.msa.common.core.page.PageResult;
import com.msa.common.web.response.ApiResponse;
import com.msa.common.web.response.ApiResponses;
import com.teamon5.livepick.order.application.facade.SellerOrderCancelFacade;
import com.teamon5.livepick.order.application.facade.SellerOrderDeliveryFacade;
import com.teamon5.livepick.order.application.facade.SellerOrderQueryFacade;
import com.teamon5.livepick.order.presentation.controller.docs.SellerOrderControllerDocs;
import com.teamon5.livepick.order.presentation.dto.SellerOrderCancelRequest;
import com.teamon5.livepick.order.presentation.dto.SellerOrderCancelResponse;
import com.teamon5.livepick.order.presentation.dto.SellerOrderDeliveryRequest;
import com.teamon5.livepick.order.presentation.dto.SellerOrderDeliveryResponse;
import com.teamon5.livepick.order.presentation.dto.SellerOrderDetailResponse;
import com.teamon5.livepick.order.presentation.dto.SellerOrderSearchRequest;
import com.teamon5.livepick.order.presentation.dto.SellerOrderSummaryResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/seller/shops/{shopId}/orders")
@RequiredArgsConstructor
public class SellerOrderController implements SellerOrderControllerDocs {

  private final SellerOrderQueryFacade sellerOrderQueryFacade;
  private final SellerOrderCancelFacade sellerOrderCancelFacade;
  private final SellerOrderDeliveryFacade sellerOrderDeliveryFacade;

  @Override
  @GetMapping
  public ResponseEntity<ApiResponse<PageResult<SellerOrderSummaryResponse>>> getShopOrders(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID shopId,
      @Valid @ModelAttribute SellerOrderSearchRequest request) {
    return ApiResponses.ok(sellerOrderQueryFacade.getShopOrders(accountId, shopId,
            request.orderStatus(), request.deliveryStatus(), request.from(), request.to(),
            request.pageOrDefault(), request.sizeOrDefault())
        .map(SellerOrderSummaryResponse::from));
  }

  @Override
  @GetMapping("/{orderShopId}")
  public ResponseEntity<ApiResponse<SellerOrderDetailResponse>> getShopOrder(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID shopId,
      @PathVariable UUID orderShopId) {
    return ApiResponses.ok(SellerOrderDetailResponse.from(
        sellerOrderQueryFacade.getShopOrder(accountId, shopId, orderShopId)));
  }

  // 취소 확정은 payment 결과 이벤트 뒤라 여기서는 요청만 받는다.
  @Override
  @PostMapping("/{orderShopId}/cancel")
  public ResponseEntity<ApiResponse<SellerOrderCancelResponse>> requestCancel(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID shopId,
      @PathVariable UUID orderShopId,
      @Valid @RequestBody SellerOrderCancelRequest request) {
    return ApiResponses.ok(SellerOrderCancelResponse.from(orderShopId,
        sellerOrderCancelFacade.requestCancel(accountId, shopId, orderShopId,
            request.reasonDetail())));
  }

  @Override
  @PatchMapping("/{orderShopId}/delivery")
  public ResponseEntity<ApiResponse<SellerOrderDeliveryResponse>> updateDelivery(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID shopId,
      @PathVariable UUID orderShopId,
      @Valid @RequestBody SellerOrderDeliveryRequest request) {
    return ApiResponses.ok(SellerOrderDeliveryResponse.from(
        sellerOrderDeliveryFacade.updateDelivery(accountId, shopId, orderShopId,
            request.deliveryStatus(), request.courierCompany(), request.trackingNumber())));
  }
}
