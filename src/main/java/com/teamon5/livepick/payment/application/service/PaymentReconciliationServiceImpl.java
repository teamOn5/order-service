package com.teamon5.livepick.payment.application.service;

import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayOutcome;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.enums.PaymentTransactionStatus;
import com.teamon5.livepick.payment.domain.enums.PaymentTransactionType;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import com.teamon5.livepick.payment.domain.repository.PaymentTransactionRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 토스 조회 결과로 승인·환불 결과를 판단하고, 반영은 승인·취소 처리와 같은 코드로 한다.
// 토스에 요청이 반영되지 않았으면 같은 멱등 키로 다시 요청한다. 이미 처리됐다면 토스가 첫 응답을 돌려준다.
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentReconciliationServiceImpl implements PaymentReconciliationService {

  static final String PG_DONE = "DONE";
  static final String PG_CANCELED = "CANCELED";
  static final Set<String> PG_NOT_APPROVED = Set.of("ABORTED", "EXPIRED");
  static final Set<String> PG_NOT_CONFIRMED = Set.of("READY", "IN_PROGRESS");
  static final String DEFAULT_CANCEL_REASON = "주문 취소";

  private final PaymentTransactionRepository paymentTransactionRepository;
  private final PaymentRepository paymentRepository;
  private final PaymentGatewayClient paymentGatewayClient;
  private final PaymentApprovalService paymentApprovalService;
  private final PaymentCancelService paymentCancelService;

  @Override
  @Transactional
  public void reconcile(UUID transactionUuid, LocalDateTime now) {
    Optional<PaymentTransaction> found =
        paymentTransactionRepository.findByTransactionUuid(transactionUuid);
    if (found.isEmpty() || !isUnsettled(found.get())) {
      return;
    }
    PaymentTransaction transaction = found.get();
    Payment payment = paymentRepository.findById(transaction.getPaymentId())
        .orElseThrow(() -> new IllegalStateException(
            "보정할 거래의 결제가 없습니다: paymentId=" + transaction.getPaymentId()));
    transaction.recordReconcileAttempt(now);
    paymentTransactionRepository.save(transaction);
    if (!isExpectedPaymentStatus(transaction, payment)) {
      log.error("보정할 거래와 결제 상태가 맞지 않습니다. 운영자 확인 필요. transactionUuid={},"
          + " type={}, paymentStatus={}", transactionUuid, transaction.getType(),
          payment.getStatus());
      return;
    }
    PaymentGatewayResult decided = decide(transaction, payment,
        paymentGatewayClient.getPayment(payment.getPaymentKey()));
    if (decided.outcome() == PaymentGatewayOutcome.UNKNOWN) {
      keepUnknown(transaction, decided);
      return;
    }
    if (transaction.getType() == PaymentTransactionType.APPROVE) {
      paymentApprovalService.complete(payment.getPaymentUuid(), transactionUuid, decided, now);
    } else {
      paymentCancelService.completeRefund(transactionUuid, decided, now);
    }
  }

  private PaymentGatewayResult decide(PaymentTransaction transaction, Payment payment,
      PaymentGatewayResult lookup) {
    if (lookup.outcome() != PaymentGatewayOutcome.SUCCESS) {
      return PaymentGatewayResult.unknown(lookup.failCode(), lookup.failMessage());
    }
    PaymentGatewayPayment pg = lookup.payment();
    if (transaction.getType() == PaymentTransactionType.APPROVE) {
      return decideApproval(transaction, payment, pg, lookup);
    }
    return decideRefund(transaction, payment, pg, lookup);
  }

  private PaymentGatewayResult decideApproval(PaymentTransaction transaction, Payment payment,
      PaymentGatewayPayment pg, PaymentGatewayResult lookup) {
    if (PG_DONE.equals(pg.status())) {
      return lookup;
    }
    if (PG_NOT_APPROVED.contains(pg.status())) {
      return PaymentGatewayResult.failed(pg.status(), "토스 결제가 승인되지 않고 끝났습니다.");
    }
    if (PG_NOT_CONFIRMED.contains(pg.status())) {
      return paymentGatewayClient.confirm(payment.getPaymentKey(), payment.getPaymentUuid(),
          transaction.getRequestedAmount(), UUID.fromString(transaction.getIdempotencyKey()));
    }
    return PaymentGatewayResult.unknown(null, "승인 거래로 판단할 수 없는 토스 상태: " + pg.status());
  }

  private PaymentGatewayResult decideRefund(PaymentTransaction transaction, Payment payment,
      PaymentGatewayPayment pg, PaymentGatewayResult lookup) {
    if (PG_CANCELED.equals(pg.status()) && pg.balanceAmount() == 0) {
      return lookup;
    }
    if (PG_DONE.equals(pg.status())) {
      String cancelReason = transaction.getCancelReason() == null
          ? DEFAULT_CANCEL_REASON : transaction.getCancelReason();
      return paymentGatewayClient.cancel(payment.getPaymentKey(),
          transaction.getRequestedAmount(), cancelReason,
          UUID.fromString(transaction.getIdempotencyKey()));
    }
    return PaymentGatewayResult.unknown(null, "환불 거래로 판단할 수 없는 토스 상태: " + pg.status());
  }

  // 마지막 확인에서도 모르면 더 조회하지 않으므로 운영자가 토스 관리자 화면에서 확인해야 한다.
  private void keepUnknown(PaymentTransaction transaction, PaymentGatewayResult result) {
    transaction.markUnknown(null, detail(result.failCode(), result.failMessage()));
    paymentTransactionRepository.save(transaction);
    if (transaction.isReconcileExhausted()) {
      log.error("PG 결과를 끝내 확인하지 못했습니다. 운영자 확인 필요. transactionUuid={}, type={},"
          + " reconcileCount={}", transaction.getTransactionUuid(), transaction.getType(),
          transaction.getReconcileCount());
    }
  }

  private static boolean isUnsettled(PaymentTransaction transaction) {
    return transaction.getStatus() == PaymentTransactionStatus.PROCESSING
        || transaction.getStatus() == PaymentTransactionStatus.UNKNOWN;
  }

  // 승인 거래는 결제가 승인 중일 때, 환불 거래는 결제가 승인된 채일 때만 결과를 반영할 수 있다.
  private static boolean isExpectedPaymentStatus(PaymentTransaction transaction,
      Payment payment) {
    PaymentStatus expected = transaction.getType() == PaymentTransactionType.APPROVE
        ? PaymentStatus.PROCESSING : PaymentStatus.APPROVED;
    return payment.getStatus() == expected;
  }

  private static String detail(String code, String message) {
    if (code == null) {
      return message;
    }
    return message == null ? code : code + ": " + message;
  }
}
