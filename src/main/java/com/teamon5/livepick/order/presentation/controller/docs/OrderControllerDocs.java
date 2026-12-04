package com.teamon5.livepick.order.presentation.controller.docs;

import com.msa.common.core.page.PageResult;
import com.msa.common.web.response.ApiResponse;
import com.teamon5.livepick.order.presentation.dto.OrderDetailResponse;
import com.teamon5.livepick.order.presentation.dto.OrderSearchRequest;
import com.teamon5.livepick.order.presentation.dto.OrderSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;

@Tag(name = "주문", description = "구매자 주문 조회 API")
public interface OrderControllerDocs {

  @Operation(summary = "내 주문 목록",
      description = "로그인한 구매자의 주문을 최신 주문순으로 조회한다."
          + " 상태와 주문일(from~to, 양 끝 포함)로 거를 수 있고 쇼핑몰별 상품까지 함께 돌려준다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "조회 성공"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
          description = "시작일이 종료일보다 늦음(ORDER40013) 또는 페이지 값 오류"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)")
  })
  ResponseEntity<ApiResponse<PageResult<OrderSummaryResponse>>> getMyOrders(
      @Parameter(description = "로그인 계정 ID (Gateway가 전달)") UUID accountId,
      @ParameterObject OrderSearchRequest request);

  @Operation(summary = "내 주문 상세",
      description = "쇼핑몰별 묶음, 상품, 적용 쿠폰, 배송지와 금액을 조회한다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "조회 성공"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "주문이 없거나 본인 주문이 아님(ORDER4040)")
  })
  ResponseEntity<ApiResponse<OrderDetailResponse>> getMyOrder(
      @Parameter(description = "로그인 계정 ID (Gateway가 전달)") UUID accountId,
      @Parameter(description = "주문 ID") UUID orderId);
}
