package com.teamon5.livepick.order.presentation.controller.docs;

import com.msa.common.web.response.ApiResponse;
import com.teamon5.livepick.order.presentation.dto.OrderReturnRequest;
import com.teamon5.livepick.order.presentation.dto.OrderReturnResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(name = "반품", description = "구매자 반품 신청·조회 API")
public interface OrderReturnControllerDocs {

  @Operation(summary = "반품 신청",
      description = "본인 주문의 쇼핑몰 묶음 반품을 신청한다. 결제 완료(PAID) 주문 중 배송이 완료되고"
          + " 구매 확정 전인 주문만 신청할 수 있고, 쇼핑몰 묶음 배송이 RETURN_REQUESTED가 된다."
          + " 판매자가 승인하면 결제액 전부를 환불한다. 구매자 귀책 사유의 반품 배송비는 기록만 하고"
          + " 환불액에서 빼지 않는다. 여러 쇼핑몰 상품이 함께 있는 주문은 아직 반품할 수 없다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201",
          description = "반품 신청 접수"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
          description = "사유·회수 방법·쇼핑몰 주문 ID 없음, 상세 사유 500자·기사 메시지 100자 초과"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "주문·쇼핑몰 주문이 없거나 본인 주문이 아님(ORDER4040)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
          description = "배송 완료 전·구매 확정 후·이미 반품 신청 중(ORDER40911),"
              + " 여러 쇼핑몰 주문(ORDER40912)")
  })
  ResponseEntity<ApiResponse<OrderReturnResponse>> requestReturn(
      @Parameter(description = OrderApiExamples.ACCOUNT_ID_DESCRIPTION, examples = {
          @ExampleObject(name = "로컬 테스트 구매자", value = OrderApiExamples.ACCOUNT_ID),
          @ExampleObject(name = "다른 계정 (남의 주문 404 확인용)",
              value = OrderApiExamples.OTHER_ACCOUNT_ID)})
      UUID accountId,
      @Parameter(description = "주문 ID (주문 생성·목록 응답의 orderId)") UUID orderId,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(examples = {
          @ExampleObject(name = "판매자 귀책 (택배 수거)",
              value = OrderApiExamples.RETURN_SELLER_FAULT),
          @ExampleObject(name = "단순 변심 (직접 발송)",
              value = OrderApiExamples.RETURN_CHANGE_OF_MIND)}))
      OrderReturnRequest request);

  @Operation(summary = "주문의 반품 신청 목록",
      description = "본인 주문의 반품 신청을 최신순으로 준다. 거절된 뒤 다시 신청하면 여러 건이고,"
          + " 첫 항목이 가장 최근 신청이다. 신청이 없으면 빈 목록이다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "조회 성공"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "주문이 없거나 본인 주문이 아님(ORDER4040)")
  })
  ResponseEntity<ApiResponse<List<OrderReturnResponse>>> getReturns(
      @Parameter(description = OrderApiExamples.ACCOUNT_ID_DESCRIPTION, examples = {
          @ExampleObject(name = "로컬 테스트 구매자", value = OrderApiExamples.ACCOUNT_ID),
          @ExampleObject(name = "다른 계정 (남의 주문 404 확인용)",
              value = OrderApiExamples.OTHER_ACCOUNT_ID)})
      UUID accountId,
      @Parameter(description = "주문 ID (주문 생성·목록 응답의 orderId)") UUID orderId);

  @Operation(summary = "반품 신청 조회",
      description = "본인 주문의 반품 신청 내용과 처리 상태(REQUESTED·APPROVED·REJECTED·COMPLETED)를 준다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "조회 성공"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "반품 신청이 없거나 본인 주문의 반품이 아님(ORDER4041)")
  })
  ResponseEntity<ApiResponse<OrderReturnResponse>> getReturn(
      @Parameter(description = OrderApiExamples.ACCOUNT_ID_DESCRIPTION, examples = {
          @ExampleObject(name = "로컬 테스트 구매자", value = OrderApiExamples.ACCOUNT_ID)})
      UUID accountId,
      @Parameter(description = "주문 ID") UUID orderId,
      @Parameter(description = "반품 ID (반품 신청 응답의 returnId)") UUID returnId);
}
