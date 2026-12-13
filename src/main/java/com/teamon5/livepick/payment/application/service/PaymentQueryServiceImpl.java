package com.teamon5.livepick.payment.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentQueryServiceImpl implements PaymentQueryService {

  private final PaymentRepository paymentRepository;

  // 결제는 OrderCreated를 받은 뒤에 생기므로, 아직 없으면 프론트가 잠시 뒤 다시 조회하도록 409로 알린다.
  @Override
  public Payment getPaymentForOrder(UUID accountUuid, UUID orderUuid) {
    requireAccount(accountUuid);
    Payment payment = paymentRepository.findByOrderUuid(orderUuid)
        .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_NOT_READY));
    payment.verifyOwner(accountUuid);
    return payment;
  }

  // 다른 사람의 결제는 있다는 사실도 알리지 않도록 없는 결제와 같은 404로 응답한다.
  @Override
  public Payment getPayment(UUID accountUuid, UUID paymentUuid) {
    requireAccount(accountUuid);
    Payment payment = paymentRepository.findByPaymentUuid(paymentUuid)
        .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_NOT_FOUND));
    payment.verifyOwner(accountUuid);
    return payment;
  }

  private static void requireAccount(UUID accountUuid) {
    if (accountUuid == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
  }
}
