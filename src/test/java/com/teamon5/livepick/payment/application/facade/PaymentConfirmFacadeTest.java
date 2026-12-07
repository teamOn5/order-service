package com.teamon5.livepick.payment.application.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import com.teamon5.livepick.payment.application.dto.PaymentApprovalStart;
import com.teamon5.livepick.payment.application.dto.PaymentConfirmOutcome;
import com.teamon5.livepick.payment.application.dto.PaymentConfirmResult;
import com.teamon5.livepick.payment.application.service.PaymentApprovalService;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.OptimisticLockingFailureException;

@ExtendWith(MockitoExtension.class)
class PaymentConfirmFacadeTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID PAYMENT_UUID = UUID.randomUUID();
  private static final String KEY = "tgen_1";
  private static final long AMOUNT = 58_000L;

  @Mock
  private PaymentApprovalService approvalService;

  @Mock
  private PaymentGatewayClient gatewayClient;

  @InjectMocks
  private PaymentConfirmFacade facade;

  private final Payment payment = Payment.create(UUID.randomUUID(), ACCOUNT, "머그", AMOUNT,
      LocalDateTime.now());
  private final PaymentTransaction transaction = PaymentTransaction.approve(1L, AMOUNT,
      LocalDateTime.now());

  @Test
  void 승인_거래_UUID를_멱등키로_PG를_부르고_결과를_반영한다() {
    PaymentGatewayResult gatewayResult = PaymentGatewayResult.failed("REJECT_CARD_COMPANY", "거절");
    PaymentConfirmResult rejected = PaymentConfirmResult.rejected(payment, "REJECT_CARD_COMPANY",
        "거절");
    givenStarted();
    given(gatewayClient.confirm(KEY, PAYMENT_UUID, AMOUNT, transaction.getTransactionUuid()))
        .willReturn(gatewayResult);
    given(approvalService.complete(eq(PAYMENT_UUID), eq(transaction.getTransactionUuid()),
        eq(gatewayResult), any())).willReturn(rejected);

    assertThat(facade.confirm(ACCOUNT, PAYMENT_UUID, KEY, AMOUNT)).isSameAs(rejected);
  }

  @Test
  void 이미_승인된_결제면_PG를_다시_부르지_않는다() {
    given(approvalService.start(eq(ACCOUNT), eq(PAYMENT_UUID), eq(KEY), eq(AMOUNT), any()))
        .willReturn(PaymentApprovalStart.alreadyApproved(payment));

    PaymentConfirmResult result = facade.confirm(ACCOUNT, PAYMENT_UUID, KEY, AMOUNT);

    assertThat(result.outcome()).isEqualTo(PaymentConfirmOutcome.APPROVED);
    verify(gatewayClient, never()).confirm(anyString(), any(), anyLong(), any());
  }

  @Test
  void 시작할_수_없으면_PG를_부르지_않고_오류를_그대로_알린다() {
    given(approvalService.start(any(), any(), any(), anyLong(), any()))
        .willThrow(new BusinessException(PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH));

    assertThatThrownBy(() -> facade.confirm(ACCOUNT, PAYMENT_UUID, KEY, AMOUNT))
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH);
    verify(gatewayClient, never()).confirm(anyString(), any(), anyLong(), any());
  }

  @Test
  void 시작이_다른_요청과_충돌하면_한_번_다시_읽어_현재_상태로_판단한다() {
    given(approvalService.start(any(), any(), any(), anyLong(), any()))
        .willThrow(new OptimisticLockingFailureException("충돌"))
        .willThrow(new BusinessException(PaymentErrorCode.PAYMENT_IN_PROGRESS));

    assertThatThrownBy(() -> facade.confirm(ACCOUNT, PAYMENT_UUID, KEY, AMOUNT))
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.PAYMENT_IN_PROGRESS);
    verify(approvalService, times(2)).start(any(), any(), any(), anyLong(), any());
  }

  @Test
  void PG_호출_뒤_결과를_저장하지_못하면_실패로_알리지_않고_확인_중으로_응답한다() {
    givenStarted();
    given(gatewayClient.confirm(any(), any(), anyLong(), any()))
        .willReturn(PaymentGatewayResult.unknown(null, "timeout"));
    given(approvalService.complete(any(), any(), any(), any()))
        .willThrow(new CannotAcquireLockException("DB 오류"));

    PaymentConfirmResult result = facade.confirm(ACCOUNT, PAYMENT_UUID, KEY, AMOUNT);

    assertThat(result.outcome()).isEqualTo(PaymentConfirmOutcome.PENDING);
    assertThat(result.payment()).isSameAs(payment);
  }

  private void givenStarted() {
    given(approvalService.start(eq(ACCOUNT), eq(PAYMENT_UUID), eq(KEY), eq(AMOUNT), any()))
        .willReturn(PaymentApprovalStart.started(payment, transaction));
  }
}
