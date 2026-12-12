package com.teamon5.livepick.payment.application.service;

import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import com.teamon5.livepick.payment.application.dto.PaymentCancelCommand;
import com.teamon5.livepick.payment.application.dto.PaymentCancelFailedEvent;
import com.teamon5.livepick.payment.application.dto.PaymentCanceledEvent;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.model.PaymentPendingCancel;
import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import com.teamon5.livepick.payment.domain.repository.PaymentPendingCancelRepository;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import com.teamon5.livepick.payment.domain.repository.PaymentTransactionRepository;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 토스 취소까지 한 트랜잭션에서 처리한다. 환불 뒤 롤백되면 Kafka가 다시 처리하고,
// 취소 거래의 멱등 키가 취소 요청 UUID라 토스는 같은 환불의 첫 응답을 돌려준다.
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentCancelServiceImpl implements PaymentCancelService {

  static final String FULL = "FULL";
  static final String REASON_CANCEL_REQUESTED = "CANCEL_REQUESTED";
  static final String PARTIAL_CANCEL_NOT_SUPPORTED = "PARTIAL_CANCEL_NOT_SUPPORTED";
  static final String PAYMENT_ALREADY_CLOSED = "PAYMENT_ALREADY_CLOSED";
  static final String DEFAULT_CANCEL_REASON = "주문 취소";

  private static final String PG_CANCELED = "CANCELED";
  // 사용자가 쓴 상세 사유는 PG로 보내지 않고, 사유 코드에 맞는 고정 문구만 보낸다.
  private static final Map<String, String> CANCEL_REASONS = Map.of(
      "BUYER_REQUEST", "구매자 취소 요청",
      "SELLER_REQUEST", "판매자 취소 요청",
      "COUPON_RESERVATION_RELEASED", "쿠폰 예약 해제로 주문 취소",
      "INVENTORY_RESERVATION_RELEASED", "재고 예약 해제로 주문 취소",
      "USER_WITHDRAWN", "회원 탈퇴로 주문 취소",
      "SELLER_APPROVED_RETURN", "반품 승인으로 환불");

  private final PaymentRepository paymentRepository;
  private final PaymentTransactionRepository paymentTransactionRepository;
  private final PaymentPendingCancelRepository paymentPendingCancelRepository;
  private final PaymentGatewayClient paymentGatewayClient;
  private final PaymentEventPublishService paymentEventPublishService;

  @Override
  @Transactional
  public void cancel(PaymentCancelCommand command, LocalDateTime now) {
    Payment payment = paymentRepository.findByOrderUuid(command.orderUuid())
        .orElseThrow(() -> new IllegalStateException(
            "취소할 결제가 아직 없습니다: orderUuid=" + command.orderUuid()));
    if (!FULL.equals(command.cancelType())) {
      publishCancelFailed(payment, command.cancelRequestUuid(), PARTIAL_CANCEL_NOT_SUPPORTED,
          "부분 취소는 아직 지원하지 않습니다.", now);
      return;
    }
    switch (payment.getStatus()) {
      case READY -> cancelBeforePayment(payment, command, now);
      case APPROVED -> refund(payment, command, now);
      case PROCESSING -> holdUntilSettled(payment, command);
      case FAILED, EXPIRED, CANCELED -> publishCancelFailed(payment, command.cancelRequestUuid(),
          PAYMENT_ALREADY_CLOSED, "이미 끝난 결제입니다.", now);
      // 부분 취소(D-5)가 정해지기 전에는 생기지 않는 상태라 재시도 후 DLQ로 보낸다.
      default -> throw new IllegalStateException("지금 취소할 수 없는 결제 상태입니다: paymentUuid="
          + payment.getPaymentUuid() + ", status=" + payment.getStatus());
    }
  }

  private void cancelBeforePayment(Payment payment, PaymentCancelCommand command,
      LocalDateTime now) {
    payment.cancelBeforePayment(now);
    Payment saved = paymentRepository.save(payment);
    publishCanceled(saved, command.cancelRequestUuid(), command.orderItemUuids(), 0L, now);
  }

  // 승인 결과를 모르는 채로 환불할 수 없으므로 요청을 저장해 두고, 승인이 끝나면 이어서 처리한다.
  private void holdUntilSettled(Payment payment, PaymentCancelCommand command) {
    if (paymentPendingCancelRepository.existsByCancelRequestUuid(command.cancelRequestUuid())) {
      log.info("이미 저장한 승인 중 취소 요청입니다. paymentUuid={}, cancelRequestUuid={}",
          payment.getPaymentUuid(), command.cancelRequestUuid());
      return;
    }
    paymentPendingCancelRepository.save(PaymentPendingCancel.create(payment.getId(),
        command.cancelRequestUuid(), command.cancelType(), command.orderItemUuids(),
        command.refundAmount(), command.reason()));
  }

  private void refund(Payment payment, PaymentCancelCommand command, LocalDateTime now) {
    if (paymentTransactionRepository.findByCancelRequestUuid(command.cancelRequestUuid())
        .isPresent()) {
      log.info("이미 환불을 시작한 취소 요청입니다. paymentUuid={}, cancelRequestUuid={}",
          payment.getPaymentUuid(), command.cancelRequestUuid());
      return;
    }
    PaymentTransaction approval = paymentTransactionRepository
        .findSucceededApproval(payment.getId())
        .orElseThrow(() -> new IllegalStateException(
            "승인 거래가 없습니다: paymentUuid=" + payment.getPaymentUuid()));
    long amount = payment.remainingAmount();
    if (command.refundAmount() != amount) {
      log.warn("주문의 환불 요청 금액과 남은 결제 금액이 다릅니다. 남은 금액으로 환불합니다."
              + " paymentUuid={}, refundAmount={}, remainingAmount={}", payment.getPaymentUuid(),
          command.refundAmount(), amount);
    }
    String cancelReason = cancelReason(command.reason());
    PaymentTransaction transaction = paymentTransactionRepository.save(
        PaymentTransaction.cancel(payment.getId(), approval.getId(), amount,
            command.cancelRequestUuid(), command.orderItemUuids(), cancelReason));
    PaymentGatewayResult result = paymentGatewayClient.cancel(payment.getPaymentKey(), amount,
        cancelReason, UUID.fromString(transaction.getIdempotencyKey()));
    applyRefundResult(payment, transaction, result, now);
  }

  @Override
  @Transactional
  public void completeRefund(UUID transactionUuid, PaymentGatewayResult result,
      LocalDateTime now) {
    PaymentTransaction transaction = paymentTransactionRepository
        .findByTransactionUuid(transactionUuid)
        .orElseThrow(() -> new IllegalStateException("환불 거래가 없습니다: " + transactionUuid));
    Payment payment = paymentRepository.findById(transaction.getPaymentId())
        .orElseThrow(() -> new IllegalStateException(
            "환불 거래의 결제가 없습니다: paymentId=" + transaction.getPaymentId()));
    applyRefundResult(payment, transaction, result, now);
  }

  private void applyRefundResult(Payment payment, PaymentTransaction transaction,
      PaymentGatewayResult result, LocalDateTime now) {
    switch (result.outcome()) {
      case SUCCESS -> completeOrHold(payment, transaction, result.payment(), now);
      case FAILED -> rejectRefund(payment, transaction, result, now);
      case UNKNOWN -> hold(transaction, detail(result.failCode(), result.failMessage()));
    }
  }

  // PG가 성공이라고 해도 전액 취소 상태가 아니면 환불로 확정하지 않고 보정(P-14)에 맡긴다.
  private void completeOrHold(Payment payment, PaymentTransaction transaction,
      PaymentGatewayPayment canceled, LocalDateTime now) {
    if (!PG_CANCELED.equals(canceled.status()) || canceled.balanceAmount() != 0) {
      log.error("PG 취소 응답이 전액 취소와 맞지 않습니다. paymentUuid={}, status={}, balanceAmount={}",
          payment.getPaymentUuid(), canceled.status(), canceled.balanceAmount());
      hold(transaction, "취소 응답 불일치: status=" + canceled.status()
          + ", balanceAmount=" + canceled.balanceAmount());
      return;
    }
    long amount = transaction.getRequestedAmount();
    transaction.succeed(canceled.lastTransactionKey(), now);
    payment.completeFullRefund(now);
    paymentTransactionRepository.save(transaction);
    Payment saved = paymentRepository.save(payment);
    publishCanceled(saved, transaction.getCancelRequestUuid(),
        transaction.getOrderItemUuids(), amount, now);
  }

  private void rejectRefund(Payment payment, PaymentTransaction transaction,
      PaymentGatewayResult rejected, LocalDateTime now) {
    transaction.fail(null, rejected.failCode(), rejected.failMessage());
    paymentTransactionRepository.save(transaction);
    publishCancelFailed(payment, transaction.getCancelRequestUuid(), rejected.failCode(),
        rejected.failMessage(), now);
  }

  // 환불됐는지 모르므로 결제는 APPROVED로 두고 이벤트도 보내지 않는다.
  private void hold(PaymentTransaction transaction, String detail) {
    transaction.markUnknown(null, detail);
    paymentTransactionRepository.save(transaction);
  }

  private void publishCanceled(Payment payment, UUID cancelRequestUuid,
      List<UUID> orderItemUuids, long canceledAmount, LocalDateTime now) {
    paymentEventPublishService.publish(new PaymentCanceledEvent(
        payment.getPaymentUuid().toString(), payment.getOrderUuid().toString(),
        cancelRequestUuid.toString(), FULL, orderItemUuids.stream().map(UUID::toString).toList(),
        canceledAmount, REASON_CANCEL_REQUESTED, instant(now)));
  }

  private void publishCancelFailed(Payment payment, UUID cancelRequestUuid, String failCode,
      String failMessage, LocalDateTime now) {
    paymentEventPublishService.publish(new PaymentCancelFailedEvent(
        payment.getPaymentUuid().toString(), payment.getOrderUuid().toString(),
        cancelRequestUuid.toString(), failCode, failMessage, instant(now)));
  }

  static String cancelReason(String reason) {
    if (reason == null) {
      return DEFAULT_CANCEL_REASON;
    }
    return CANCEL_REASONS.getOrDefault(reason, DEFAULT_CANCEL_REASON);
  }

  private static Instant instant(LocalDateTime time) {
    return time.atZone(ZoneId.systemDefault()).toInstant();
  }

  private static String detail(String code, String message) {
    if (code == null) {
      return message;
    }
    return message == null ? code : code + ": " + message;
  }
}
