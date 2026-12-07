package com.teamon5.livepick.payment.application.service;

import com.teamon5.livepick.payment.domain.model.Payment;
import java.util.UUID;

public interface PaymentQueryService {

  Payment getPaymentForOrder(UUID accountUuid, UUID orderUuid);

  Payment getPayment(UUID accountUuid, UUID paymentUuid);
}
