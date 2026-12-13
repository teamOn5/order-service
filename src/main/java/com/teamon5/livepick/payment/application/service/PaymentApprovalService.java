package com.teamon5.livepick.payment.application.service;

import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import com.teamon5.livepick.payment.application.dto.PaymentApprovalStart;
import com.teamon5.livepick.payment.application.dto.PaymentConfirmResult;
import java.time.LocalDateTime;
import java.util.UUID;

public interface PaymentApprovalService {

  PaymentApprovalStart start(UUID accountUuid, UUID paymentUuid, String paymentKey, long amount,
      LocalDateTime now);

  PaymentConfirmResult complete(UUID paymentUuid, UUID transactionUuid,
      PaymentGatewayResult gatewayResult, LocalDateTime now);
}
