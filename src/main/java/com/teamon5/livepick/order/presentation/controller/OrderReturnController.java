package com.teamon5.livepick.order.presentation.controller;

import com.msa.common.web.response.ApiResponse;
import com.msa.common.web.response.ApiResponses;
import com.teamon5.livepick.order.application.service.OrderReturnService;
import com.teamon5.livepick.order.presentation.controller.docs.OrderReturnControllerDocs;
import com.teamon5.livepick.order.presentation.dto.OrderReturnRequest;
import com.teamon5.livepick.order.presentation.dto.OrderReturnResponse;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping("/api/v1/orders/{orderId}/returns")
@RequiredArgsConstructor
public class OrderReturnController implements OrderReturnControllerDocs {

  private final OrderReturnService orderReturnService;

  @Override
  @PostMapping
  public ResponseEntity<ApiResponse<OrderReturnResponse>> requestReturn(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID orderId,
      @Valid @RequestBody OrderReturnRequest request) {
    return ApiResponses.created(OrderReturnResponse.from(
        orderReturnService.requestReturn(accountId, orderId, request.toCommand())));
  }

  @Override
  @GetMapping
  public ResponseEntity<ApiResponse<List<OrderReturnResponse>>> getReturns(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID orderId) {
    return ApiResponses.ok(orderReturnService.getReturns(accountId, orderId).stream()
        .map(OrderReturnResponse::from)
        .toList());
  }

  @Override
  @GetMapping("/{returnId}")
  public ResponseEntity<ApiResponse<OrderReturnResponse>> getReturn(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID orderId,
      @PathVariable UUID returnId) {
    return ApiResponses.ok(OrderReturnResponse.from(
        orderReturnService.getReturn(accountId, orderId, returnId)));
  }
}
