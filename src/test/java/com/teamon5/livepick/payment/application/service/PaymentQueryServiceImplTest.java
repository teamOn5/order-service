package com.teamon5.livepick.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentQueryServiceImplTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID ORDER = UUID.randomUUID();

  @Mock
  private PaymentRepository paymentRepository;

  @InjectMocks
  private PaymentQueryServiceImpl paymentQueryService;

  @Test
  void 본인_주문의_결제를_돌려준다() {
    Payment payment = Payment.create(ORDER, ACCOUNT, "머그", 13_000L, LocalDateTime.now());
    given(paymentRepository.findByOrderUuid(ORDER)).willReturn(Optional.of(payment));

    assertThat(paymentQueryService.getPaymentForOrder(ACCOUNT, ORDER)).isSameAs(payment);
  }

  @Test
  void 결제가_아직_없으면_준비_중으로_알린다() {
    given(paymentRepository.findByOrderUuid(ORDER)).willReturn(Optional.empty());

    assertThatThrownBy(() -> paymentQueryService.getPaymentForOrder(ACCOUNT, ORDER))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.PAYMENT_NOT_READY);
  }

  @Test
  void 다른_사람의_결제는_없는_결제로_숨긴다() {
    given(paymentRepository.findByOrderUuid(ORDER)).willReturn(Optional.of(
        Payment.create(ORDER, UUID.randomUUID(), "머그", 13_000L, LocalDateTime.now())));

    assertThatThrownBy(() -> paymentQueryService.getPaymentForOrder(ACCOUNT, ORDER))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.PAYMENT_NOT_FOUND);
  }

  @Test
  void 계정이_없으면_조회하지_않고_인증_오류로_알린다() {
    assertThatThrownBy(() -> paymentQueryService.getPaymentForOrder(null, ORDER))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(CommonErrorCode.UNAUTHORIZED);
    verifyNoInteractions(paymentRepository);
  }

  @Test
  void 결제_ID로_본인_결제를_돌려준다() {
    Payment payment = Payment.create(ORDER, ACCOUNT, "머그", 13_000L, LocalDateTime.now());
    given(paymentRepository.findByPaymentUuid(payment.getPaymentUuid()))
        .willReturn(Optional.of(payment));

    assertThat(paymentQueryService.getPayment(ACCOUNT, payment.getPaymentUuid()))
        .isSameAs(payment);
  }

  @Test
  void 결제_ID로_조회할_때_없거나_다른_사람의_결제면_같은_404로_숨긴다() {
    Payment others = Payment.create(ORDER, UUID.randomUUID(), "머그", 13_000L,
        LocalDateTime.now());
    given(paymentRepository.findByPaymentUuid(others.getPaymentUuid()))
        .willReturn(Optional.of(others));

    assertThatThrownBy(() -> paymentQueryService.getPayment(ACCOUNT, others.getPaymentUuid()))
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.PAYMENT_NOT_FOUND);
    assertThatThrownBy(() -> paymentQueryService.getPayment(ACCOUNT, UUID.randomUUID()))
        .extracting("errorCode")
        .isEqualTo(PaymentErrorCode.PAYMENT_NOT_FOUND);
  }

  @Test
  void 결제_ID로_조회할_때_계정이_없으면_조회하지_않는다() {
    assertThatThrownBy(() -> paymentQueryService.getPayment(null, UUID.randomUUID()))
        .extracting("errorCode")
        .isEqualTo(CommonErrorCode.UNAUTHORIZED);
    verifyNoInteractions(paymentRepository);
  }
}
