package com.teamon5.livepick.payment.application.facade;

import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import com.teamon5.livepick.payment.application.dto.PaymentApprovalStart;
import com.teamon5.livepick.payment.application.dto.PaymentConfirmResult;
import com.teamon5.livepick.payment.application.service.PaymentApprovalService;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

// PG 호출이 길어질 수 있어 DB 트랜잭션 밖에서 부른다. 호출 전후를 각각 짧은 트랜잭션으로 저장한다.
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentConfirmFacade {

  private final PaymentApprovalService paymentApprovalService;
  private final PaymentGatewayClient paymentGatewayClient;

  public PaymentConfirmResult confirm(UUID accountUuid, UUID paymentUuid, String paymentKey,
      long amount) {
    PaymentApprovalStart start = start(accountUuid, paymentUuid, paymentKey, amount);
    if (start.isAlreadyApproved()) {
      return PaymentConfirmResult.approved(start.payment());
    }
    UUID transactionUuid = start.transaction().getTransactionUuid();
    PaymentGatewayResult gatewayResult = paymentGatewayClient.confirm(paymentKey, paymentUuid,
        amount, transactionUuid);
    try {
      return paymentApprovalService.complete(paymentUuid, transactionUuid, gatewayResult,
          LocalDateTime.now());
    } catch (RuntimeException e) {
      // PG는 승인했을 수 있으므로 실패로 알리지 않는다. 거래가 PROCESSING으로 남아 보정(P-14)이 확정한다.
      log.error("PG 승인 결과를 저장하지 못했습니다. paymentUuid={}, transactionUuid={}, outcome={}",
          paymentUuid, transactionUuid, gatewayResult.outcome(), e);
      return PaymentConfirmResult.pending(start.payment());
    }
  }

  // 동시에 승인을 시작해 충돌하면 다시 읽어서, 앞선 요청이 바꾼 상태에 맞는 오류로 응답한다.
  private PaymentApprovalStart start(UUID accountUuid, UUID paymentUuid, String paymentKey,
      long amount) {
    try {
      return paymentApprovalService.start(accountUuid, paymentUuid, paymentKey, amount,
          LocalDateTime.now());
    } catch (OptimisticLockingFailureException e) {
      return paymentApprovalService.start(accountUuid, paymentUuid, paymentKey, amount,
          LocalDateTime.now());
    }
  }
}
