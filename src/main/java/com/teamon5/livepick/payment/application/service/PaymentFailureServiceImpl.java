package com.teamon5.livepick.payment.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.payment.application.dto.PaymentFailedEvent;
import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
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
public class PaymentFailureServiceImpl implements PaymentFailureService {

  // 사용자가 결제창을 닫은 것이라 15분 안에 다시 결제할 수 있도록 READY로 둔다.
  static final String USER_CANCELED = "PAY_PROCESS_CANCELED";

  private final PaymentRepository paymentRepository;
  private final PaymentEventPublishService paymentEventPublishService;

  // 승인 중·완료된 결제를 늦게 도착한 실패 리다이렉트로 덮지 않도록 READY일 때만 실패로 바꾼다.
  @Override
  @Transactional
  public Payment fail(UUID accountUuid, UUID paymentUuid, String failCode, String failMessage,
      LocalDateTime now) {
    if (accountUuid == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
    Payment payment = paymentRepository.findByPaymentUuid(paymentUuid)
        .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_NOT_FOUND));
    payment.verifyOwner(accountUuid);
    if (USER_CANCELED.equals(failCode) || payment.getStatus() != PaymentStatus.READY) {
      log.info("결제 상태를 바꾸지 않는 실패 알림입니다. paymentUuid={}, status={}, code={}",
          paymentUuid, payment.getStatus(), failCode);
      return payment;
    }
    payment.fail(failCode, failMessage);
    Payment saved = paymentRepository.save(payment);
    paymentEventPublishService.publish(new PaymentFailedEvent(
        saved.getPaymentUuid().toString(), saved.getOrderUuid().toString(),
        saved.getFailCode(), saved.getFailMessage(),
        now.atZone(ZoneId.systemDefault()).toInstant()));
    return saved;
  }
}
