package com.teamon5.livepick.order.presentation.controller.docs;

import com.msa.common.web.response.ApiResponse;
import com.teamon5.livepick.order.presentation.dto.OrderReturnResponse;
import com.teamon5.livepick.order.presentation.dto.SellerOrderReturnRejectRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(name = "판매자 반품", description = "판매자 반품 조회·승인·거절 API. 쇼핑몰 관리자만 사용할 수 있다.")
public interface SellerOrderReturnControllerDocs {

  @Operation(summary = "반품 신청 조회",
      description = "쇼핑몰 주문의 가장 최근 반품 신청(사유·상세·회수 방법·기사 메시지·처리 상태)을 준다."
          + " 승인·거절 전에 사유를 확인할 때 쓴다. 끝난 신청(거절·완료)도 포함한다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "조회 성공"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
          description = "판매자 역할(SELLER·MANAGER)이 아니거나 쇼핑몰 관리자가 아님(COMMON4030)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "반품 신청이 없거나 다른 쇼핑몰의 주문(ORDER4041)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "502",
          description = "shop-service 권한 조회 실패(COMMON5020)")
  })
  @Parameter(in = ParameterIn.HEADER, name = "X-User-Role",
      description = OrderApiExamples.USER_ROLE_DESCRIPTION,
      schema = @Schema(type = "string", allowableValues = {"SELLER", "MANAGER", "MEMBER"},
          defaultValue = "SELLER"))
  ResponseEntity<ApiResponse<OrderReturnResponse>> getReturn(
      @Parameter(description = OrderApiExamples.ACCOUNT_ID_DESCRIPTION, examples =
          @ExampleObject(name = "로컬 테스트 판매자 (local은 모든 쇼핑몰 권한 통과)",
              value = OrderApiExamples.ACCOUNT_ID))
      UUID accountId,
      @Parameter(description = "쇼핑몰 ID", examples =
          @ExampleObject(name = "로컬 테스트 쇼핑몰", value = OrderApiExamples.SHOP_ID))
      UUID shopId,
      @Parameter(description = "쇼핑몰 주문 ID (쇼핑몰 주문 목록 응답의 orderShopId)")
      UUID orderShopId);

  @Operation(summary = "반품 승인",
      description = "신청된 반품을 승인한다. 주문은 CANCEL_REQUESTED가 되고 결제액 전부의 환불을 요청한다."
          + " 반품 완료(COMPLETED)와 주문 CANCELED는 환불이 끝난 뒤 반영되고,"
          + " 환불이 실패하면 반품은 REQUESTED로 돌아가 다시 승인할 수 있다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "승인 (환불 요청 접수)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
          description = "판매자 역할(SELLER·MANAGER)이 아니거나 쇼핑몰 관리자가 아님(COMMON4030)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "없거나 다른 쇼핑몰의 주문(ORDER4040), 진행 중인 반품 신청 없음(ORDER4041)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
          description = "이미 승인·거절됐거나 처리할 수 없는 반품 상태(ORDER40913)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "502",
          description = "shop-service 권한 조회 실패(COMMON5020)")
  })
  @Parameter(in = ParameterIn.HEADER, name = "X-User-Role",
      description = OrderApiExamples.USER_ROLE_DESCRIPTION,
      schema = @Schema(type = "string", allowableValues = {"SELLER", "MANAGER", "MEMBER"},
          defaultValue = "SELLER"))
  ResponseEntity<ApiResponse<OrderReturnResponse>> approve(
      @Parameter(description = OrderApiExamples.ACCOUNT_ID_DESCRIPTION, examples =
          @ExampleObject(name = "로컬 테스트 판매자 (local은 모든 쇼핑몰 권한 통과)",
              value = OrderApiExamples.ACCOUNT_ID))
      UUID accountId,
      @Parameter(description = "쇼핑몰 ID", examples =
          @ExampleObject(name = "로컬 테스트 쇼핑몰", value = OrderApiExamples.SHOP_ID))
      UUID shopId,
      @Parameter(description = "쇼핑몰 주문 ID (쇼핑몰 주문 목록 응답의 orderShopId)")
      UUID orderShopId);

  @Operation(summary = "반품 거절",
      description = "신청된 반품을 거절한다. 쇼핑몰 주문의 배송 상태는 DELIVERED로 돌아간다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "거절"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
          description = "거절 사유가 없거나 255자 초과"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
          description = "판매자 역할(SELLER·MANAGER)이 아니거나 쇼핑몰 관리자가 아님(COMMON4030)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "없거나 다른 쇼핑몰의 주문(ORDER4040), 진행 중인 반품 신청 없음(ORDER4041)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
          description = "이미 승인·거절됐거나 처리할 수 없는 반품 상태(ORDER40913)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "502",
          description = "shop-service 권한 조회 실패(COMMON5020)")
  })
  @Parameter(in = ParameterIn.HEADER, name = "X-User-Role",
      description = OrderApiExamples.USER_ROLE_DESCRIPTION,
      schema = @Schema(type = "string", allowableValues = {"SELLER", "MANAGER", "MEMBER"},
          defaultValue = "SELLER"))
  ResponseEntity<ApiResponse<OrderReturnResponse>> reject(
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
          @ExampleObject(name = "사유 입력", value = "{\"rejectReason\": \"사용 흔적이 있어 반품할 수 없습니다.\"}"),
          @ExampleObject(name = "사유 없음 (400)", value = "{\"rejectReason\": \"\"}")}))
      SellerOrderReturnRejectRequest request);
}
