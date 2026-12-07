package com.teamon5.livepick.payment.application.service;

import com.teamon5.livepick.payment.application.dto.PaymentCancelCommand;
import com.teamon5.livepick.payment.domain.enums.PaymentPendingCancelStatus;
import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.model.PaymentPendingCancel;
import com.teamon5.livepick.payment.domain.repository.PaymentPendingCancelRepository;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 취소 처리와 대기 요청 완료를 한 트랜잭션으로 묶는다. 다른 인스턴스가 같은 요청을 동시에 처리하면
// 환불 거래의 취소 요청 유니크나 대기 요청의 버전 충돌로 한쪽만 반영된다.
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentPendingCancelServiceImpl implements PaymentPendingCancelService {

  private final PaymentPendingCancelRepository paymentPendingCancelRepository;
  private final PaymentRepository paymentRepository;
  private final PaymentCancelService paymentCancelService;

  @Override
  @Transactional
  public boolean process(Long pendingCancelId, LocalDateTime now) {
    Optional<PaymentPendingCancel> found = paymentPendingCancelRepository.findById(pendingCancelId);
    if (found.isEmpty() || found.get().getStatus() != PaymentPendingCancelStatus.WAITING) {
      return false;
    }
    PaymentPendingCancel pendingCancel = found.get();
    Payment payment = paymentRepository.findById(pendingCancel.getPaymentId())
        .orElseThrow(() -> new IllegalStateException(
            "대기 요청의 결제가 없습니다: paymentId=" + pendingCancel.getPaymentId()));
    if (payment.getStatus() == PaymentStatus.PROCESSING) {
      return false;
    }
    if (payment.getStatus() == PaymentStatus.FAILED) {
      // 승인이 실패하면 PaymentFailed로 주문이 이미 취소되므로 따로 알리지 않는다.
      log.info("승인이 실패한 결제라 환불 없이 취소 요청을 끝냅니다. paymentUuid={}, cancelRequestUuid={}",
          payment.getPaymentUuid(), pendingCancel.getCancelRequestUuid());
    } else {
      paymentCancelService.cancel(command(payment, pendingCancel), now);
    }
    pendingCancel.complete(now);
    paymentPendingCancelRepository.save(pendingCancel);
    return true;
  }

  private static PaymentCancelCommand command(Payment payment,
      PaymentPendingCancel pendingCancel) {
    return new PaymentCancelCommand(payment.getOrderUuid(), pendingCancel.getCancelRequestUuid(),
        pendingCancel.getCancelType(), pendingCancel.getOrderItemUuids(),
        pendingCancel.getRefundAmount(), pendingCancel.getReason());
  }
}
