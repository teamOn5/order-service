package com.teamon5.livepick.order.presentation.controller;

import com.msa.common.web.response.ApiResponse;
import com.msa.common.web.response.ApiResponses;
import com.teamon5.livepick.order.application.facade.SellerOrderReturnFacade;
import com.teamon5.livepick.order.presentation.controller.docs.SellerOrderReturnControllerDocs;
import com.teamon5.livepick.order.presentation.dto.OrderReturnResponse;
import com.teamon5.livepick.order.presentation.dto.SellerOrderReturnRejectRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/seller/shops/{shopId}/orders/{orderShopId}/return")
@RequiredArgsConstructor
public class SellerOrderReturnController implements SellerOrderReturnControllerDocs {

  private final SellerOrderReturnFacade sellerOrderReturnFacade;

  @Override
  @GetMapping
  public ResponseEntity<ApiResponse<OrderReturnResponse>> getReturn(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID shopId,
      @PathVariable UUID orderShopId) {
    return ApiResponses.ok(OrderReturnResponse.from(
        sellerOrderReturnFacade.get(accountId, shopId, orderShopId)));
  }

  // 반품 완료는 payment 환불 결과 이벤트 뒤라 여기서는 환불 요청까지만 한다.
  @Override
  @PostMapping("/approve")
  public ResponseEntity<ApiResponse<OrderReturnResponse>> approve(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID shopId,
      @PathVariable UUID orderShopId) {
    return ApiResponses.ok(OrderReturnResponse.from(
        sellerOrderReturnFacade.approve(accountId, shopId, orderShopId)));
  }

  @Override
  @PostMapping("/reject")
  public ResponseEntity<ApiResponse<OrderReturnResponse>> reject(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID shopId,
      @PathVariable UUID orderShopId,
      @Valid @RequestBody SellerOrderReturnRejectRequest request) {
    return ApiResponses.ok(OrderReturnResponse.from(
        sellerOrderReturnFacade.reject(accountId, shopId, orderShopId, request.rejectReason())));
  }
}
