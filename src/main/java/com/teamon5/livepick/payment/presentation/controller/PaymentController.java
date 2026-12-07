package com.teamon5.livepick.payment.presentation.controller;

import com.msa.common.web.response.ApiResponse;
import com.msa.common.web.response.ApiResponses;
import com.teamon5.livepick.payment.application.service.PaymentQueryService;
import com.teamon5.livepick.payment.presentation.controller.docs.PaymentControllerDocs;
import com.teamon5.livepick.payment.presentation.dto.PaymentPrepareResponse;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController implements PaymentControllerDocs {

  private final PaymentQueryService paymentQueryService;

  @Override
  @GetMapping("/orders/{orderId}")
  public ResponseEntity<ApiResponse<PaymentPrepareResponse>> getPaymentForOrder(
      @RequestHeader(value = "X-Account-Id", required = false) UUID accountId,
      @PathVariable UUID orderId) {
    return ApiResponses.ok(
        PaymentPrepareResponse.from(paymentQueryService.getPaymentForOrder(accountId, orderId)));
  }
}
