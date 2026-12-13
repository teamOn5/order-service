package com.teamon5.livepick.order.presentation.controller.docs;

import com.msa.common.core.page.PageResult;
import com.msa.common.web.response.ApiResponse;
import com.teamon5.livepick.order.presentation.dto.SellerOrderCancelRequest;
import com.teamon5.livepick.order.presentation.dto.SellerOrderCancelResponse;
import com.teamon5.livepick.order.presentation.dto.SellerOrderDeliveryRequest;
import com.teamon5.livepick.order.presentation.dto.SellerOrderDeliveryResponse;
import com.teamon5.livepick.order.presentation.dto.SellerOrderDetailResponse;
import com.teamon5.livepick.order.presentation.dto.SellerOrderSearchRequest;
import com.teamon5.livepick.order.presentation.dto.SellerOrderSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;

@Tag(name = "판매자 주문", description = "판매자 쇼핑몰 주문 조회·취소·배송 API. 쇼핑몰 관리자만 사용할 수 있다.")
public interface SellerOrderControllerDocs {

  @Operation(summary = "쇼핑몰 주문 목록",
      description = "쇼핑몰의 결제된 주문을 쇼핑몰 주문 단위로 최신순 조회한다."
          + " 결제 전 주문은 제외하고, 주문 상태·배송 상태·주문일(from~to, 양 끝 포함)로 거를 수 있다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "조회 성공"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
          description = "시작일이 종료일보다 늦음(ORDER40013) 또는 페이지 값 오류"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
          description = "판매자 역할(SELLER·MANAGER)이 아니거나 쇼핑몰 관리자가 아님(COMMON4030)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "502",
          description = "shop-service 권한 조회 실패(COMMON5020)")
  })
  @Parameter(in = ParameterIn.HEADER, name = "X-User-Role",
      description = OrderApiExamples.USER_ROLE_DESCRIPTION,
      schema = @Schema(type = "string", allowableValues = {"SELLER", "MANAGER", "MEMBER"},
          defaultValue = "SELLER"))
  ResponseEntity<ApiResponse<PageResult<SellerOrderSummaryResponse>>> getShopOrders(
      @Parameter(description = OrderApiExamples.ACCOUNT_ID_DESCRIPTION, examples =
          @ExampleObject(name = "로컬 테스트 판매자 (local은 모든 쇼핑몰 권한 통과)",
              value = OrderApiExamples.ACCOUNT_ID))
      UUID accountId,
      @Parameter(description = "쇼핑몰 ID", examples =
          @ExampleObject(name = "로컬 테스트 쇼핑몰", value = OrderApiExamples.SHOP_ID))
      UUID shopId,
      @ParameterObject SellerOrderSearchRequest request);

  @Operation(summary = "쇼핑몰 주문 상세",
      description = "쇼핑몰 주문의 금액, 상품, 배송 정보(수령인·주소·요청사항)를 조회한다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "조회 성공"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
          description = "판매자 역할(SELLER·MANAGER)이 아니거나 쇼핑몰 관리자가 아님(COMMON4030)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "없거나 다른 쇼핑몰의 주문이거나 결제 전 주문(ORDER4040)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "502",
          description = "shop-service 권한 조회 실패(COMMON5020)")
  })
  @Parameter(in = ParameterIn.HEADER, name = "X-User-Role",
      description = OrderApiExamples.USER_ROLE_DESCRIPTION,
      schema = @Schema(type = "string", allowableValues = {"SELLER", "MANAGER", "MEMBER"},
          defaultValue = "SELLER"))
  ResponseEntity<ApiResponse<SellerOrderDetailResponse>> getShopOrder(
      @Parameter(description = OrderApiExamples.ACCOUNT_ID_DESCRIPTION, examples =
          @ExampleObject(name = "로컬 테스트 판매자 (local은 모든 쇼핑몰 권한 통과)",
              value = OrderApiExamples.ACCOUNT_ID))
      UUID accountId,
      @Parameter(description = "쇼핑몰 ID", examples =
          @ExampleObject(name = "로컬 테스트 쇼핑몰", value = OrderApiExamples.SHOP_ID))
      UUID shopId,
      @Parameter(description = "쇼핑몰 주문 ID (쇼핑몰 주문 목록 응답의 orderShopId)")
      UUID orderShopId);

  @Operation(summary = "쇼핑몰 주문 취소 요청",
      description = "판매자가 쇼핑몰 주문 전체의 취소를 요청한다. 주문은 CANCEL_REQUESTED가 되고,"
          + " 취소 확정(CANCELED)은 결제 취소·환불이 끝난 뒤 반영된다. 환불 요청 금액은 남은 결제액 전부다."
          + " 여러 쇼핑몰 상품이 함께 있는 주문은 부분 취소 정책이 정해지기 전까지 취소할 수 없다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "취소 요청 접수 (확정 전)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
          description = "취소 사유가 없거나 500자 초과"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
          description = "판매자 역할(SELLER·MANAGER)이 아니거나 쇼핑몰 관리자가 아님(COMMON4030)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "없거나 다른 쇼핑몰의 주문이거나 결제 전 주문(ORDER4040)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
          description = "이미 취소 요청 중(ORDER4095), 배송 시작 이후(ORDER4096),"
              + " 여러 쇼핑몰 주문(ORDER4097), 이미 취소됐거나 취소할 수 없는 상태(ORDER4090)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "502",
          description = "shop-service 권한 조회 실패(COMMON5020)")
  })
  @Parameter(in = ParameterIn.HEADER, name = "X-User-Role",
      description = OrderApiExamples.USER_ROLE_DESCRIPTION,
      schema = @Schema(type = "string", allowableValues = {"SELLER", "MANAGER", "MEMBER"},
          defaultValue = "SELLER"))
  ResponseEntity<ApiResponse<SellerOrderCancelResponse>> requestCancel(
      @Parameter(description = OrderApiExamples.ACCOUNT_ID_DESCRIPTION, examples =
          @ExampleObject(name = "로컬 테스트 판매자 (local은 모든 쇼핑몰 권한 통과)",
              value = OrderApiExamples.ACCOUNT_ID))
      UUID accountId,
      @Parameter(description = "쇼핑몰 ID", examples =
          @ExampleObject(name = "로컬 테스트 쇼핑몰", value = OrderApiExamples.SHOP_ID))
      UUID shopId,
      @Parameter(description = "쇼핑몰 주문 ID (쇼핑몰 주문 목록 응답의 orderShopId)")
      UUID orderShopId,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(examples = {
          @ExampleObject(name = "사유 입력", value = OrderApiExamples.SELLER_CANCEL),
          @ExampleObject(name = "사유 없음 (400)", value = OrderApiExamples.CANCEL_EMPTY)}))
      SellerOrderCancelRequest request);

  @Operation(summary = "쇼핑몰 주문 배송 상태 변경",
      description = "IN_DELIVERY: 택배사·송장번호를 등록해 발송한다(배송 준비 중 → 배송 중)."
          + " 이미 배송 중이면 송장 정보를 고친다. DELIVERED: 배송 중 → 배송 완료."
          + " 결제 완료(PAID) 주문만 바꿀 수 있고, 바뀌면 구매자 알림용 이벤트를 남긴다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "변경 성공"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
          description = "택배사·송장번호 누락 또는 길이 초과(ORDER40017),"
              + " 판매자가 바꿀 수 없는 배송 상태(ORDER40018)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
          description = "판매자 역할(SELLER·MANAGER)이 아니거나 쇼핑몰 관리자가 아님(COMMON4030)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "없거나 다른 쇼핑몰의 주문이거나 결제 전 주문(ORDER4040)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
          description = "결제 완료 상태가 아님(취소 요청 중 등, ORDER4090),"
              + " 현재 배송 상태에서 바꿀 수 없음(ORDER4098), 이미 같은 배송 정보(ORDER4099)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "502",
          description = "shop-service 권한 조회 실패(COMMON5020)")
  })
  @Parameter(in = ParameterIn.HEADER, name = "X-User-Role",
      description = OrderApiExamples.USER_ROLE_DESCRIPTION,
      schema = @Schema(type = "string", allowableValues = {"SELLER", "MANAGER", "MEMBER"},
          defaultValue = "SELLER"))
  ResponseEntity<ApiResponse<SellerOrderDeliveryResponse>> updateDelivery(
      @Parameter(description = OrderApiExamples.ACCOUNT_ID_DESCRIPTION, examples =
          @ExampleObject(name = "로컬 테스트 판매자 (local은 모든 쇼핑몰 권한 통과)",
              value = OrderApiExamples.ACCOUNT_ID))
      UUID accountId,
      @Parameter(description = "쇼핑몰 ID", examples =
          @ExampleObject(name = "로컬 테스트 쇼핑몰", value = OrderApiExamples.SHOP_ID))
      UUID shopId,
      @Parameter(description = "쇼핑몰 주문 ID (쇼핑몰 주문 목록 응답의 orderShopId)")
      UUID orderShopId,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(examples = {
          @ExampleObject(name = "발송 · 송장 등록 또는 수정 (IN_DELIVERY)",
              value = OrderApiExamples.DELIVERY_SHIP),
          @ExampleObject(name = "배송 완료 (DELIVERED)", value = OrderApiExamples.DELIVERY_DONE),
          @ExampleObject(name = "송장번호 없이 발송 (400 ORDER40017)",
              value = OrderApiExamples.DELIVERY_SHIP_NO_TRACKING)}))
      SellerOrderDeliveryRequest request);
}
