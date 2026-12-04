package com.teamon5.livepick.order.presentation.controller;

import com.msa.common.core.page.PageResult;
import com.msa.common.web.response.ApiResponse;
import com.msa.common.web.response.ApiResponses;
import com.teamon5.livepick.order.application.dto.OrderCreateResult;
import com.teamon5.livepick.order.application.facade.OrderCreateFacade;
import com.teamon5.livepick.order.application.service.OrderQueryService;
import com.teamon5.livepick.order.presentation.controller.docs.OrderControllerDocs;
import com.teamon5.livepick.order.presentation.dto.OrderCreateRequest;
import com.teamon5.livepick.order.presentation.dto.OrderCreateResponse;
import com.teamon5.livepick.order.presentation.dto.OrderDetailResponse;
import com.teamon5.livepick.order.presentation.dto.OrderSearchRequest;
import com.teamon5.livepick.order.presentation.dto.OrderSummaryResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class OrderController implements OrderControllerDocs {

  private final OrderQueryService orderQueryService;
  private final OrderCreateFacade orderCreateFacade;

  // 새로 만들면 201, 같은 Idempotency-Key로 이미 만든 주문이면 200으로 그 주문을 돌려준다.
  @Override
  @PostMapping
  public ResponseEntity<ApiResponse<OrderCreateResponse>> createOrder(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      @Valid @RequestBody OrderCreateRequest request) {
    OrderCreateResult result =
        orderCreateFacade.create(accountId, idempotencyKey, request.toCommand());
    OrderCreateResponse response = OrderCreateResponse.from(result.order());
    return result.created() ? ApiResponses.created(response) : ApiResponses.ok(response);
  }

  @Override
  @GetMapping
  public ResponseEntity<ApiResponse<PageResult<OrderSummaryResponse>>> getMyOrders(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @Valid @ModelAttribute OrderSearchRequest request) {
    return ApiResponses.ok(orderQueryService.getMyOrders(accountId, request.status(),
            request.from(), request.to(), request.pageOrDefault(), request.sizeOrDefault())
        .map(OrderSummaryResponse::from));
  }

  @Override
  @GetMapping("/{orderId}")
  public ResponseEntity<ApiResponse<OrderDetailResponse>> getMyOrder(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID orderId) {
    return ApiResponses.ok(
        OrderDetailResponse.from(orderQueryService.getMyOrder(accountId, orderId)));
  }
}
