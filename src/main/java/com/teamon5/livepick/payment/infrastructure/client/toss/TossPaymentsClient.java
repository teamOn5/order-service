package com.teamon5.livepick.payment.infrastructure.client.toss;

import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Slf4j
@Component
@Profile("!local | toss")
public class TossPaymentsClient implements PaymentGatewayClient {

  private static final String IDEMPOTENCY_KEY = "Idempotency-Key";

  private final RestClient restClient;

  public TossPaymentsClient(@Qualifier(TossPaymentsConfig.REST_CLIENT) RestClient restClient) {
    this.restClient = restClient;
  }

  @Override
  public PaymentGatewayResult confirm(String paymentKey, UUID paymentUuid, long amount,
      UUID idempotencyKey) {
    return call("승인", TossRejectCodes.CONFIRM, () -> restClient.post()
        .uri("/v1/payments/confirm")
        .header(IDEMPOTENCY_KEY, idempotencyKey.toString())
        .contentType(MediaType.APPLICATION_JSON)
        .body(Map.of("paymentKey", paymentKey, "orderId", paymentUuid.toString(),
            "amount", amount))
        .retrieve()
        .body(TossPaymentResponse.class));
  }

  @Override
  public PaymentGatewayResult cancel(String paymentKey, long cancelAmount, String cancelReason,
      UUID idempotencyKey) {
    return call("취소", TossRejectCodes.CANCEL, () -> restClient.post()
        .uri("/v1/payments/{paymentKey}/cancel", paymentKey)
        .header(IDEMPOTENCY_KEY, idempotencyKey.toString())
        .contentType(MediaType.APPLICATION_JSON)
        .body(Map.of("cancelReason", cancelReason, "cancelAmount", cancelAmount))
        .retrieve()
        .body(TossPaymentResponse.class));
  }

  // 조회는 결과를 확인하려고 부르는 것이라 오류가 나도 실패로 확정하지 않는다.
  @Override
  public PaymentGatewayResult getPayment(String paymentKey) {
    return call("조회", Set.of(), () -> restClient.get()
        .uri("/v1/payments/{paymentKey}", paymentKey)
        .retrieve()
        .body(TossPaymentResponse.class));
  }

  private PaymentGatewayResult call(String action, Set<String> rejectCodes,
      Supplier<TossPaymentResponse> request) {
    try {
      TossPaymentResponse response = request.get();
      if (response == null) {
        log.warn("토스 {} 응답 본문이 없습니다.", action);
        return PaymentGatewayResult.unknown(null, "응답 본문 없음");
      }
      return PaymentGatewayResult.success(response.toGatewayPayment());
    } catch (RestClientResponseException e) {
      TossErrorResponse error = readError(e);
      String code = error == null ? null : error.code();
      String message = error == null ? e.getStatusText() : error.message();
      if (e.getStatusCode().is4xxClientError() && code != null && rejectCodes.contains(code)) {
        return PaymentGatewayResult.failed(code, message);
      }
      log.warn("토스 {} 결과를 알 수 없습니다. status={}, code={}, message={}", action,
          e.getStatusCode().value(), code, message);
      return PaymentGatewayResult.unknown(code, message);
    } catch (RestClientException e) {
      log.warn("토스 {} 호출에 실패해 결과를 알 수 없습니다.", action, e);
      return PaymentGatewayResult.unknown(null, e.getMessage());
    }
  }

  // 게이트웨이 오류 페이지처럼 JSON이 아닌 본문이면 코드 없이 다룬다.
  private static TossErrorResponse readError(RestClientResponseException e) {
    try {
      return e.getResponseBodyAs(TossErrorResponse.class);
    } catch (RuntimeException parseFailure) {
      return null;
    }
  }
}
