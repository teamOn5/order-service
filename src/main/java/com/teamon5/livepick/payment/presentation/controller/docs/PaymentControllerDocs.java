package com.teamon5.livepick.payment.presentation.controller.docs;

import com.msa.common.web.response.ApiResponse;
import com.teamon5.livepick.payment.presentation.dto.PaymentPrepareResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
      @Parameter(description = "로그인 계정 ID (Gateway가 전달)") UUID accountId,
      @Parameter(description = "주문 ID") UUID orderId);
}
