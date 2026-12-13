package com.teamon5.livepick.payment.presentation.controller.docs;

import com.msa.common.web.response.ApiResponse;
import com.teamon5.livepick.payment.presentation.dto.PaymentConfirmRequest;
import com.teamon5.livepick.payment.presentation.dto.PaymentConfirmResponse;
import com.teamon5.livepick.payment.presentation.dto.PaymentDetailResponse;
import com.teamon5.livepick.payment.presentation.dto.PaymentFailRequest;
import com.teamon5.livepick.payment.presentation.dto.PaymentFailResponse;
import com.teamon5.livepick.payment.presentation.dto.PaymentPrepareResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(name = "결제", description = "토스페이먼츠 결제위젯 결제 API")
public interface PaymentControllerDocs {

  @Operation(summary = "결제 준비 조회",
      description = "주문의 결제위젯 값(paymentId, 금액, customerKey 등)을 조회한다."
          + " 상태와 상관없이 현재 결제를 돌려주고, 프론트는 status가 READY일 때만 위젯을 띄운다."
          + " 주문 직후 결제가 아직 만들어지지 않았으면 409를 돌려주므로 잠시 뒤 다시 조회한다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "조회 성공"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "본인 결제가 아님(PAYMENT4040)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
          description = "결제 준비 중(PAYMENT4090). 0.5~1초 뒤 다시 조회")
  })
  ResponseEntity<ApiResponse<PaymentPrepareResponse>> getPaymentForOrder(
      @Parameter(description = PaymentApiExamples.ACCOUNT_ID_DESCRIPTION, examples = {
          @ExampleObject(name = "로컬 테스트 구매자", value = PaymentApiExamples.ACCOUNT_ID),
          @ExampleObject(name = "다른 계정 (남의 결제 404 확인용)",
              value = PaymentApiExamples.OTHER_ACCOUNT_ID)})
      UUID accountId,
      @Parameter(description = "주문 ID (주문 생성 응답의 orderId)") UUID orderId);

  @Operation(summary = "결제 조회",
      description = "결제 상태, 결제수단, 영수증, 누적 환불 금액을 조회한다."
          + " 승인 요청이 202(결과 확인 중)였다면 이 API로 최종 상태를 확인한다."
          + " failCode·failMessage는 FAILED일 때만 있다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "조회 성공"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "결제가 없거나 본인 결제가 아님(PAYMENT4040)")
  })
  ResponseEntity<ApiResponse<PaymentDetailResponse>> getPayment(
      @Parameter(description = PaymentApiExamples.ACCOUNT_ID_DESCRIPTION, examples = {
          @ExampleObject(name = "로컬 테스트 구매자", value = PaymentApiExamples.ACCOUNT_ID),
          @ExampleObject(name = "다른 계정 (남의 결제 404 확인용)",
              value = PaymentApiExamples.OTHER_ACCOUNT_ID)})
      UUID accountId,
      @Parameter(description = "결제 ID (결제 준비 조회 응답의 paymentId)") UUID paymentId);

  @Operation(summary = "결제 승인",
      description = "결제위젯 successUrl로 받은 paymentKey·amount로 토스 승인을 요청한다."
          + " 금액이 결제 금액과 다르면 토스를 부르지 않는다."
          + " 같은 paymentKey로 이미 승인된 결제면 다시 승인하지 않고 200으로 돌려준다."
          + " 결과를 알 수 없으면 202로 응답하고, 결과는 이벤트로 주문에 반영된다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "승인 완료 또는 이미 승인된 결제"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "202",
          description = "결과 확인 중(COMMON2020), status=PROCESSING"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
          description = "요청 값 오류(COMMON4000), 금액 불일치(PAYMENT4000)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "402",
          description = "토스가 결제를 거절함(PAYMENT4020). errors[0]의 value가 토스 오류 코드,"
              + " reason이 토스 메시지. 결제는 FAILED, 주문은 취소된다"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "결제가 없거나 본인 결제가 아님(PAYMENT4040)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
          description = "이미 승인 처리 중(PAYMENT4091), 결제할 수 없는 상태·만료(PAYMENT4092)")
  })
  ResponseEntity<ApiResponse<PaymentConfirmResponse>> confirm(
      @Parameter(description = PaymentApiExamples.ACCOUNT_ID_DESCRIPTION, examples = {
          @ExampleObject(name = "로컬 테스트 구매자", value = PaymentApiExamples.ACCOUNT_ID),
          @ExampleObject(name = "다른 계정 (남의 결제 404 확인용)",
              value = PaymentApiExamples.OTHER_ACCOUNT_ID)})
      UUID accountId,
      @Parameter(description = "결제 ID (결제 준비 조회 응답의 paymentId, 토스에는 orderId로 넘긴다)")
      UUID paymentId,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "amount는 결제 준비 조회의"
          + " 금액으로 바꿔서 보낸다. local 프로필은 paymentKey 접두어로 토스 응답을 흉내 낸다"
          + " (fail_ 거절, unknown_ 결과 확인 중, 그 밖에는 승인).",
          content = @Content(examples = {
              @ExampleObject(name = "승인 (200)", value = PaymentApiExamples.CONFIRM_SUCCESS),
              @ExampleObject(name = "카드사 거절 (402 PAYMENT4020, local)",
                  value = PaymentApiExamples.CONFIRM_REJECTED),
              @ExampleObject(name = "결과 확인 중 (202 COMMON2020, local)",
                  value = PaymentApiExamples.CONFIRM_UNKNOWN)}))
      PaymentConfirmRequest request);

  @Operation(summary = "결제 실패 알림",
      description = "결제위젯 failUrl로 받은 code·message를 알린다."
          + " PAY_PROCESS_CANCELED(사용자 취소)는 결제를 READY로 두어 다시 결제할 수 있다."
          + " 그 밖의 코드는 READY일 때만 FAILED로 바꾸고 주문은 취소된다."
          + " READY가 아니면 상태를 바꾸지 않고 현재 상태를 돌려준다.")
  @ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
          description = "처리 후 현재 결제 상태"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
          description = "요청 값 오류(COMMON4000)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
          description = "로그인 필요(COMMON4010)"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
          description = "결제가 없거나 본인 결제가 아님(PAYMENT4040)")
  })
  ResponseEntity<ApiResponse<PaymentFailResponse>> fail(
      @Parameter(description = PaymentApiExamples.ACCOUNT_ID_DESCRIPTION, examples = {
          @ExampleObject(name = "로컬 테스트 구매자", value = PaymentApiExamples.ACCOUNT_ID),
          @ExampleObject(name = "다른 계정 (남의 결제 404 확인용)",
              value = PaymentApiExamples.OTHER_ACCOUNT_ID)})
      UUID accountId,
      @Parameter(description = "결제 ID (결제 준비 조회 응답의 paymentId, 토스에는 orderId로 넘긴다)")
      UUID paymentId,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "failUrl로 받은 토스 오류 코드."
          + " 예시는 자주 나오는 코드다.",
          content = @Content(examples = {
              @ExampleObject(name = "사용자가 결제창을 닫음 (READY 유지, 다시 결제 가능)",
                  value = PaymentApiExamples.FAIL_USER_CANCELED),
              @ExampleObject(name = "결제 중단 (FAILED, 주문 취소)",
                  value = PaymentApiExamples.FAIL_ABORTED),
              @ExampleObject(name = "카드사 거절 (FAILED, 주문 취소)",
                  value = PaymentApiExamples.FAIL_CARD_REJECTED)}))
      PaymentFailRequest request);
}
