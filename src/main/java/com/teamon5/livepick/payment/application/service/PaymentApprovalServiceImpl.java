package com.teamon5.livepick.payment.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import com.teamon5.livepick.payment.application.dto.PaymentApprovalStart;
import com.teamon5.livepick.payment.application.dto.PaymentApprovedEvent;
import com.teamon5.livepick.payment.application.dto.PaymentConfirmResult;
import com.teamon5.livepick.payment.application.dto.PaymentFailedEvent;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import com.teamon5.livepick.payment.domain.repository.PaymentTransactionRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentApprovalServiceImpl implements PaymentApprovalService {

  private static final String PG_APPROVED = "DONE";

  private final PaymentRepository paymentRepository;
  private final PaymentTransactionRepository paymentTransactionRepository;
  private final PaymentEventPublishService paymentEventPublishService;

  // 결제를 PROCESSING으로 바꿔 두면 다른 승인 요청과 만료가 이 결제를 건드리지 못한다.
  @Override
  @Transactional
  public PaymentApprovalStart start(UUID accountUuid, UUID paymentUuid, String paymentKey,
      long amount, LocalDateTime now) {
    if (accountUuid == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
    Payment payment = findPayment(paymentUuid);
    payment.verifyOwner(accountUuid);
    if (payment.isApprovedWith(paymentKey) && payment.getAmount() == amount) {
      return PaymentApprovalStart.alreadyApproved(payment);
    }
    payment.startApproval(paymentKey, amount, now);
    Payment saved = paymentRepository.save(payment);
    PaymentTransaction transaction = paymentTransactionRepository.save(
        PaymentTransaction.approve(saved.getId(), amount, now));
    return PaymentApprovalStart.started(saved, transaction);
  }

  // 상태 변경과 결과 이벤트를 한 트랜잭션에서 저장한다.
  @Override
  @Transactional
  public PaymentConfirmResult complete(UUID paymentUuid, UUID transactionUuid,
      PaymentGatewayResult gatewayResult, LocalDateTime now) {
    Payment payment = findPayment(paymentUuid);
    PaymentTransaction transaction = paymentTransactionRepository
        .findByTransactionUuid(transactionUuid)
        .orElseThrow(() -> new IllegalStateException("승인 거래가 없습니다: " + transactionUuid));
    return switch (gatewayResult.outcome()) {
      case SUCCESS -> approveOrHold(payment, transaction, gatewayResult.payment(), now);
      case FAILED -> reject(payment, transaction, gatewayResult, now);
      case UNKNOWN -> hold(payment, transaction,
          detail(gatewayResult.failCode(), gatewayResult.failMessage()));
    };
  }

  // PG가 성공이라고 해도 금액·결제 키·상태가 맞지 않으면 승인으로 확정하지 않고 보정에 맡긴다.
  private PaymentConfirmResult approveOrHold(Payment payment, PaymentTransaction transaction,
      PaymentGatewayPayment approved, LocalDateTime now) {
    if (!PG_APPROVED.equals(approved.status()) || approved.totalAmount() != payment.getAmount()
        || !payment.getPaymentKey().equals(approved.paymentKey())) {
      log.error("PG 승인 응답이 결제와 맞지 않습니다. paymentUuid={}, status={}, amount={}/{}",
          payment.getPaymentUuid(), approved.status(), approved.totalAmount(),
          payment.getAmount());
      return hold(payment, transaction, "승인 응답 불일치: status=" + approved.status()
          + ", totalAmount=" + approved.totalAmount());
    }
    LocalDateTime approvedAt = approved.approvedAt() == null ? now : approved.approvedAt();
    transaction.succeed(approved.lastTransactionKey(), now);
    payment.approve(approved.method(), approved.receiptUrl(), approvedAt);
    paymentTransactionRepository.save(transaction);
    Payment saved = paymentRepository.save(payment);
    paymentEventPublishService.publish(new PaymentApprovedEvent(
        saved.getPaymentUuid().toString(), saved.getOrderUuid().toString(), saved.getAmount(),
        saved.getMethod(), approvedAt.atZone(ZoneId.systemDefault()).toInstant()));
    return PaymentConfirmResult.approved(saved);
  }

  private PaymentConfirmResult reject(Payment payment, PaymentTransaction transaction,
      PaymentGatewayResult rejected, LocalDateTime now) {
    transaction.fail(null, rejected.failCode(), rejected.failMessage());
    payment.fail(rejected.failCode(), rejected.failMessage());
    paymentTransactionRepository.save(transaction);
    Payment saved = paymentRepository.save(payment);
    paymentEventPublishService.publish(new PaymentFailedEvent(
        saved.getPaymentUuid().toString(), saved.getOrderUuid().toString(),
        saved.getFailCode(), saved.getFailMessage(),
        now.atZone(ZoneId.systemDefault()).toInstant()));
    return PaymentConfirmResult.rejected(saved, rejected.failCode(), rejected.failMessage());
  }

  // 결제는 PROCESSING으로 두어 만료되지 않게 하고, 거래를 UNKNOWN으로 남겨 보정(P-14)이 확정한다.
  private PaymentConfirmResult hold(Payment payment, PaymentTransaction transaction,
      String detail) {
    transaction.markUnknown(null, detail);
    paymentTransactionRepository.save(transaction);
    return PaymentConfirmResult.pending(payment);
  }

  private Payment findPayment(UUID paymentUuid) {
    return paymentRepository.findByPaymentUuid(paymentUuid)
        .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_NOT_FOUND));
  }

  private static String detail(String code, String message) {
    if (code == null) {
      return message;
    }
    return message == null ? code : code + ": " + message;
  }
}
