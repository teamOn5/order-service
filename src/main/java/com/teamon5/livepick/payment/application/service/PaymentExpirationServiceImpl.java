package com.teamon5.livepick.payment.application.service;

import com.teamon5.livepick.payment.application.dto.PaymentCanceledEvent;
import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentExpirationServiceImpl implements PaymentExpirationService {

  static final String REASON_EXPIRED = "EXPIRED";
  static final String CANCEL_TYPE_FULL = "FULL";

  private final PaymentRepository paymentRepository;
  private final PaymentEventPublishService paymentEventPublishService;

  // 대상을 고른 뒤 승인이 시작됐을 수 있으므로 다시 읽어 READY이고 만료됐을 때만 바꾼다.
  @Override
  @Transactional
  public boolean expire(UUID paymentUuid, LocalDateTime now) {
    Optional<Payment> found = paymentRepository.findByPaymentUuid(paymentUuid);
    if (found.isEmpty() || !isExpirable(found.get(), now)) {
      return false;
    }
    Payment payment = found.get();
    payment.expire(now);
    Payment saved = paymentRepository.save(payment);
    paymentEventPublishService.publish(new PaymentCanceledEvent(
        saved.getPaymentUuid().toString(), saved.getOrderUuid().toString(), null,
        CANCEL_TYPE_FULL, List.of(), 0L, REASON_EXPIRED,
        now.atZone(ZoneId.systemDefault()).toInstant()));
    return true;
  }

  private static boolean isExpirable(Payment payment, LocalDateTime now) {
    return payment.getStatus() == PaymentStatus.READY && payment.isExpiredAt(now);
  }
}
