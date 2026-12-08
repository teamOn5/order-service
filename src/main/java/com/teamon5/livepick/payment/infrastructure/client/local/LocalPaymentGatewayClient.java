package com.teamon5.livepick.payment.infrastructure.client.local;

import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment.PaymentGatewayCancel;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

// 토스 없이 로컬에서 결제 흐름을 확인하기 위한 대체 구현이다. paymentKey 접두어로 결과를 고른다.
// - fail_    : 카드사 거절
// - unknown_ : 응답을 못 받았지만 토스에서는 승인된 것으로 남김(조회하면 DONE, P-14 보정 확인용)
// - 그 밖    : 승인 성공
// local,toss로 띄우면 이 구현 대신 실제 토스 테스트 API(TossPaymentsClient)를 쓴다.
@Component
@Profile("local & !toss")
public class LocalPaymentGatewayClient implements PaymentGatewayClient {

  static final String FAIL_PREFIX = "fail_";
  static final String UNKNOWN_PREFIX = "unknown_";

  private final Map<String, PaymentGatewayPayment> payments = new ConcurrentHashMap<>();

  @Override
  public PaymentGatewayResult confirm(String paymentKey, UUID paymentUuid, long amount,
      UUID idempotencyKey) {
    if (paymentKey.startsWith(FAIL_PREFIX)) {
      return PaymentGatewayResult.failed("REJECT_CARD_COMPANY", "결제 승인이 거절되었습니다.");
    }
    PaymentGatewayPayment approved = new PaymentGatewayPayment(paymentKey,
        "local_approve_" + idempotencyKey, paymentUuid.toString(), "DONE", "카드", amount, amount,
        LocalDateTime.now(), "https://dashboard.tosspayments.com/receipt/local/" + paymentKey,
        List.of());
    payments.put(paymentKey, approved);
    if (paymentKey.startsWith(UNKNOWN_PREFIX)) {
      return PaymentGatewayResult.unknown(null, "로컬 대체 구현: 응답 없음");
    }
    return PaymentGatewayResult.success(approved);
  }

  @Override
  public PaymentGatewayResult cancel(String paymentKey, long cancelAmount, String cancelReason,
      UUID idempotencyKey) {
    PaymentGatewayPayment payment = payments.get(paymentKey);
    if (payment == null) {
      return PaymentGatewayResult.unknown("NOT_FOUND_PAYMENT", "존재하지 않는 결제 정보 입니다.");
    }
    long balance = payment.balanceAmount() - cancelAmount;
    PaymentGatewayPayment canceled = new PaymentGatewayPayment(paymentKey,
        "local_cancel_" + idempotencyKey, payment.orderId(),
        balance == 0 ? "CANCELED" : "PARTIAL_CANCELED", payment.method(),
        payment.totalAmount(), balance, payment.approvedAt(), payment.receiptUrl(),
        List.of(new PaymentGatewayCancel(idempotencyKey.toString(), cancelAmount,
            LocalDateTime.now(), "DONE")));
    payments.put(paymentKey, canceled);
    return PaymentGatewayResult.success(canceled);
  }

  @Override
  public PaymentGatewayResult getPayment(String paymentKey) {
    return Optional.ofNullable(payments.get(paymentKey))
        .map(PaymentGatewayResult::success)
        .orElseGet(() -> PaymentGatewayResult.unknown("NOT_FOUND_PAYMENT",
            "존재하지 않는 결제 정보 입니다."));
  }
}
