package com.teamon5.livepick.order.presentation.controller;

import com.msa.common.core.page.PageResult;
import com.msa.common.web.response.ApiResponse;
import com.msa.common.web.response.ApiResponses;
import com.teamon5.livepick.order.application.service.SellerOrderQueryService;
import com.teamon5.livepick.order.presentation.controller.docs.SellerOrderControllerDocs;
import com.teamon5.livepick.order.presentation.dto.SellerOrderDetailResponse;
import com.teamon5.livepick.order.presentation.dto.SellerOrderSearchRequest;
import com.teamon5.livepick.order.presentation.dto.SellerOrderSummaryResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/seller/shops/{shopId}/orders")
@RequiredArgsConstructor
public class SellerOrderController implements SellerOrderControllerDocs {

  private final SellerOrderQueryService sellerOrderQueryService;

  @Override
  @GetMapping
  public ResponseEntity<ApiResponse<PageResult<SellerOrderSummaryResponse>>> getShopOrders(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID shopId,
      @Valid @ModelAttribute SellerOrderSearchRequest request) {
    return ApiResponses.ok(sellerOrderQueryService.getShopOrders(accountId, shopId,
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
        sellerOrderQueryService.getShopOrder(accountId, shopId, orderShopId)));
  }
}
