package com.teamon5.livepick.payment.presentation.controller;

import com.msa.common.web.response.ApiResponse;
import com.msa.common.web.response.ApiResponses;
import com.msa.common.web.response.FieldErrorResponse;
import com.teamon5.livepick.payment.application.dto.PaymentConfirmResult;
import com.teamon5.livepick.payment.application.facade.PaymentConfirmFacade;
import com.teamon5.livepick.payment.application.facade.PaymentFailureFacade;
import com.teamon5.livepick.payment.application.service.PaymentQueryService;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import com.teamon5.livepick.payment.presentation.controller.docs.PaymentControllerDocs;
import com.teamon5.livepick.payment.presentation.dto.PaymentConfirmRequest;
import com.teamon5.livepick.payment.presentation.dto.PaymentConfirmResponse;
import com.teamon5.livepick.payment.presentation.dto.PaymentDetailResponse;
import com.teamon5.livepick.payment.presentation.dto.PaymentFailRequest;
import com.teamon5.livepick.payment.presentation.dto.PaymentFailResponse;
import com.teamon5.livepick.payment.presentation.dto.PaymentPrepareResponse;
import jakarta.validation.Valid;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController implements PaymentControllerDocs {

  // 공통 모듈에 202 성공 코드가 없어 같은 형식으로 만든다.
  static final String ACCEPTED_CODE = "COMMON2020";
  static final String ACCEPTED_MESSAGE = "결제 결과를 확인하고 있습니다.";
  static final String FAIL_CODE_FIELD = "failCode";

  private final PaymentQueryService paymentQueryService;
  private final PaymentConfirmFacade paymentConfirmFacade;
  private final PaymentFailureFacade paymentFailureFacade;

  @Override
  @GetMapping("/orders/{orderId}")
  public ResponseEntity<ApiResponse<PaymentPrepareResponse>> getPaymentForOrder(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID orderId) {
    return ApiResponses.ok(
        PaymentPrepareResponse.from(paymentQueryService.getPaymentForOrder(accountId, orderId)));
  }

  @Override
  @GetMapping("/{paymentId}")
  public ResponseEntity<ApiResponse<PaymentDetailResponse>> getPayment(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID paymentId) {
    return ApiResponses.ok(
        PaymentDetailResponse.from(paymentQueryService.getPayment(accountId, paymentId)));
  }

  // 승인 200, 결과 확인 중 202, PG 거절 402(errors에 PG 오류 코드)로 응답한다.
  @Override
  @PostMapping("/{paymentId}/confirm")
  public ResponseEntity<ApiResponse<PaymentConfirmResponse>> confirm(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID paymentId,
      @Valid @RequestBody PaymentConfirmRequest request) {
    PaymentConfirmResult result = paymentConfirmFacade.confirm(accountId, paymentId,
        request.paymentKey(), request.amount());
    PaymentConfirmResponse response = PaymentConfirmResponse.from(result.payment());
    return switch (result.outcome()) {
      case APPROVED -> ApiResponses.ok(response);
      case PENDING -> ResponseEntity.status(HttpStatus.ACCEPTED).body(new ApiResponse<>(
          HttpStatus.ACCEPTED.value(), ACCEPTED_CODE, ACCEPTED_MESSAGE, response, List.of(),
          Instant.now().truncatedTo(ChronoUnit.MILLIS)));
      case REJECTED -> ResponseEntity.status(PaymentErrorCode.PAYMENT_REJECTED.status())
          .body(ApiResponse.fail(PaymentErrorCode.PAYMENT_REJECTED, List.of(
              FieldErrorResponse.of(FAIL_CODE_FIELD, result.failCode(),
                  result.failMessage()))));
    };
  }

  // 상태를 바꾸지 않은 경우(사용자 취소, READY가 아닌 결제)도 현재 상태를 200으로 돌려준다.
  @Override
  @PostMapping("/{paymentId}/fail")
  public ResponseEntity<ApiResponse<PaymentFailResponse>> fail(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID paymentId,
      @Valid @RequestBody PaymentFailRequest request) {
    return ApiResponses.ok(PaymentFailResponse.from(
        paymentFailureFacade.fail(accountId, paymentId, request.code(), request.message())));
  }
}
