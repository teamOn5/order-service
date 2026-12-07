package com.teamon5.livepick.order.presentation.controller.docs;

import com.msa.common.core.page.PageResult;
import com.msa.common.web.response.ApiResponse;
import com.teamon5.livepick.order.presentation.dto.OrderCancelRequest;
import com.teamon5.livepick.order.presentation.dto.OrderCancelResponse;
import com.teamon5.livepick.order.presentation.dto.OrderCreateRequest;
import com.teamon5.livepick.order.presentation.dto.OrderCreateResponse;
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

@Tag(name = "주문", description = "구매자 주문 생성·조회 API")
public interface OrderControllerDocs {

  @Operation(summary = "주문 생성",
      description = "장바구니·바로구매 주문을 만든다. 금액은 서버가 상품·쇼핑몰·쿠폰 조회 결과로 계산하고,"
          + " 재고와 쿠폰을 예약한 뒤 결제 전(CREATED) 상태로 저장한다."
          + " 같은 Idempotency-Key로 다시 요청하면 새로 만들지 않고 처음 만든 주문을 200으로 돌려준다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201",
          description = "주문 생성"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "같은 Idempotency-Key로 이미 만든 주문"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
          description = "요청 값 오류, Idempotency-Key 없음·100자 초과(ORDER4009),"
              + " 배송지 없음(ORDER40015), 다른 쇼핑몰 상품(ORDER40014),"
              + " 같은 상품 중복(ORDER40016), 쓸 수 없는 쿠폰(ORDER40022)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
          description = "재고 부족(ORDER4092), 주문할 수 없는 쇼핑몰(ORDER4093)·상품(ORDER4094),"
              + " 다른 주문이 쓰는 쿠폰(ORDER40921)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "502",
          description = "상품·배송지·재고·쿠폰 서비스 호출 실패(COMMON5020)")
  })
  ResponseEntity<ApiResponse<OrderCreateResponse>> createOrder(
      @Parameter(description = "로그인 계정 ID (Gateway가 전달)") UUID accountId,
      @Parameter(description = "중복 주문 방지 키 (필수, 1~100자)")
      String idempotencyKey,
      OrderCreateRequest request);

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

  @Operation(summary = "주문 취소 요청",
      description = "본인 주문 전체의 취소를 요청한다. 결제 전(CREATED)과 결제 후(PAID) 모두 가능하고,"
          + " 주문은 CANCEL_REQUESTED가 된다. 취소 확정(CANCELED)은 결제 취소·환불이 끝난 뒤 반영되며"
          + " 그 전까지 재고·쿠폰은 그대로 둔다. 환불 요청 금액은 결제 전이면 0, 결제 후면 남은 결제액 전부다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "취소 요청 접수 (확정 전)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
          description = "취소 사유 500자 초과"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "주문이 없거나 본인 주문이 아님(ORDER4040)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
          description = "이미 취소 요청 중(ORDER4095), 배송 시작 이후(ORDER4096),"
              + " 이미 취소됐거나 취소할 수 없는 상태(ORDER4090)")
  })
  ResponseEntity<ApiResponse<OrderCancelResponse>> requestCancel(
      @Parameter(description = "로그인 계정 ID (Gateway가 전달)") UUID accountId,
      @Parameter(description = "주문 ID") UUID orderId,
      OrderCancelRequest request);
}
