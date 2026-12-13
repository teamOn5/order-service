package com.teamon5.livepick.payment.presentation.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.web.exception.GlobalExceptionHandler;
import com.teamon5.livepick.payment.application.dto.PaymentConfirmResult;
import com.teamon5.livepick.payment.application.facade.PaymentConfirmFacade;
import com.teamon5.livepick.payment.application.facade.PaymentFailureFacade;
import com.teamon5.livepick.payment.application.service.PaymentQueryService;
import com.teamon5.livepick.payment.domain.enums.PaymentStatus;
import com.teamon5.livepick.payment.domain.exception.PaymentErrorCode;
import com.teamon5.livepick.payment.domain.model.Payment;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class PaymentControllerTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID ORDER = UUID.randomUUID();
  private static final LocalDateTime ORDERED_AT = LocalDateTime.of(2026, 12, 7, 10, 0);

  private final PaymentQueryService service = mock(PaymentQueryService.class);
  private final PaymentConfirmFacade facade = mock(PaymentConfirmFacade.class);
  private final PaymentFailureFacade failureFacade = mock(PaymentFailureFacade.class);
  private final MockMvc mockMvc = MockMvcBuilders
      .standaloneSetup(new PaymentController(service, facade, failureFacade))
      .setControllerAdvice(new GlobalExceptionHandler())
      .build();

  @Test
  void 결제위젯에_넘길_값을_응답한다() throws Exception {
    Payment payment = Payment.create(ORDER, ACCOUNT, "울 니트 외 1건", 58_000L, ORDERED_AT);
    when(service.getPaymentForOrder(ACCOUNT, ORDER)).thenReturn(payment);

    mockMvc.perform(get("/api/v1/payments/orders/{orderId}", ORDER)
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.paymentId").value(payment.getPaymentUuid().toString()))
        .andExpect(jsonPath("$.data.orderId").value(ORDER.toString()))
        .andExpect(jsonPath("$.data.orderName").value("울 니트 외 1건"))
        .andExpect(jsonPath("$.data.amount").value(58_000))
        .andExpect(jsonPath("$.data.customerKey").value(ACCOUNT.toString()))
        .andExpect(jsonPath("$.data.status").value("READY"))
        .andExpect(jsonPath("$.data.expiresAt").value("2026-12-07T10:15:00"))
        .andExpect(jsonPath("$.data.id").doesNotExist())
        .andExpect(jsonPath("$.data.accountUuid").doesNotExist());
  }

  @Test
  void 결제가_아직_없으면_409로_다시_조회하라고_알린다() throws Exception {
    when(service.getPaymentForOrder(ACCOUNT, ORDER))
        .thenThrow(new BusinessException(PaymentErrorCode.PAYMENT_NOT_READY));

    mockMvc.perform(get("/api/v1/payments/orders/{orderId}", ORDER)
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PAYMENT4090"));
  }

  @Test
  void 다른_사람의_결제는_404로_응답한다() throws Exception {
    when(service.getPaymentForOrder(ACCOUNT, ORDER))
        .thenThrow(new BusinessException(PaymentErrorCode.PAYMENT_NOT_FOUND));

    mockMvc.perform(get("/api/v1/payments/orders/{orderId}", ORDER)
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("PAYMENT4040"));
  }

  @Test
  void 계정_헤더가_없으면_서비스에_null로_넘겨_401을_받는다() throws Exception {
    when(service.getPaymentForOrder(null, ORDER))
        .thenThrow(new BusinessException(CommonErrorCode.UNAUTHORIZED));

    mockMvc.perform(get("/api/v1/payments/orders/{orderId}", ORDER))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("COMMON4010"));

    verify(service).getPaymentForOrder(null, ORDER);
  }

  @Test
  void 주문_ID가_UUID가_아니면_400으로_거절한다() throws Exception {
    mockMvc.perform(get("/api/v1/payments/orders/{orderId}", "not-a-uuid")
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isBadRequest());
  }

  @Test
  void 승인되면_200으로_결제수단과_영수증을_응답하고_요청값을_넘긴다() throws Exception {
    Payment payment = payment(PaymentStatus.APPROVED);
    when(facade.confirm(ACCOUNT, payment.getPaymentUuid(), "tgen_1", 58_000L))
        .thenReturn(PaymentConfirmResult.approved(payment));

    confirm(payment.getPaymentUuid(), "{\"paymentKey\":\"tgen_1\",\"amount\":58000}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON2000"))
        .andExpect(jsonPath("$.data.paymentId").value(payment.getPaymentUuid().toString()))
        .andExpect(jsonPath("$.data.status").value("APPROVED"))
        .andExpect(jsonPath("$.data.amount").value(58_000))
        .andExpect(jsonPath("$.data.method").value("카드"))
        .andExpect(jsonPath("$.data.approvedAt").value("2026-12-07T10:05:00"))
        .andExpect(jsonPath("$.data.receiptUrl").value("https://receipt/1"));
  }

  @Test
  void 결과를_모르면_202와_확인_중_코드로_응답한다() throws Exception {
    Payment payment = payment(PaymentStatus.PROCESSING);
    when(facade.confirm(any(), any(), anyString(), anyLong()))
        .thenReturn(PaymentConfirmResult.pending(payment));

    confirm(payment.getPaymentUuid(), "{\"paymentKey\":\"tgen_1\",\"amount\":58000}")
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.status").value(202))
        .andExpect(jsonPath("$.code").value("COMMON2020"))
        .andExpect(jsonPath("$.data.status").value("PROCESSING"))
        .andExpect(jsonPath("$.data.approvedAt").doesNotExist());
  }

  @Test
  void PG가_거절하면_402와_errors에_PG_오류_코드를_담는다() throws Exception {
    Payment payment = payment(PaymentStatus.FAILED);
    when(facade.confirm(any(), any(), anyString(), anyLong())).thenReturn(
        PaymentConfirmResult.rejected(payment, "REJECT_CARD_COMPANY", "결제 승인이 거절되었습니다."));

    confirm(payment.getPaymentUuid(), "{\"paymentKey\":\"tgen_1\",\"amount\":58000}")
        .andExpect(status().isPaymentRequired())
        .andExpect(jsonPath("$.code").value("PAYMENT4020"))
        .andExpect(jsonPath("$.errors[0].field").value("failCode"))
        .andExpect(jsonPath("$.errors[0].value").value("REJECT_CARD_COMPANY"))
        .andExpect(jsonPath("$.errors[0].reason").value("결제 승인이 거절되었습니다."));
  }

  @Test
  void 처리_중인_결제는_409로_응답한다() throws Exception {
    when(facade.confirm(any(), any(), anyString(), anyLong()))
        .thenThrow(new BusinessException(PaymentErrorCode.PAYMENT_IN_PROGRESS));

    confirm(UUID.randomUUID(), "{\"paymentKey\":\"tgen_1\",\"amount\":58000}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PAYMENT4091"));
  }

  @Test
  void paymentKey나_금액이_없거나_paymentKey가_200자를_넘으면_400으로_거절한다() throws Exception {
    confirm(UUID.randomUUID(), "{\"amount\":58000}").andExpect(status().isBadRequest());
    confirm(UUID.randomUUID(), "{\"paymentKey\":\"tgen_1\"}")
        .andExpect(status().isBadRequest());
    confirm(UUID.randomUUID(), "{\"paymentKey\":\"" + "k".repeat(201) + "\",\"amount\":1}")
        .andExpect(status().isBadRequest());

    verifyNoInteractions(facade);
  }

  @Test
  void 실패_알림은_코드와_메시지를_넘기고_현재_상태를_200으로_응답한다() throws Exception {
    Payment payment = payment(PaymentStatus.FAILED);
    when(failureFacade.fail(ACCOUNT, payment.getPaymentUuid(), "PAY_PROCESS_ABORTED", "중단"))
        .thenReturn(payment);

    mockMvc.perform(post("/api/v1/payments/{paymentId}/fail", payment.getPaymentUuid())
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"code\":\"PAY_PROCESS_ABORTED\",\"message\":\"중단\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.paymentId").value(payment.getPaymentUuid().toString()))
        .andExpect(jsonPath("$.data.orderId").value(ORDER.toString()))
        .andExpect(jsonPath("$.data.status").value("FAILED"));
  }

  @Test
  void 실패_알림의_code가_없거나_메시지가_500자를_넘으면_400으로_거절한다() throws Exception {
    mockMvc.perform(post("/api/v1/payments/{paymentId}/fail", UUID.randomUUID())
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"중단\"}"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(post("/api/v1/payments/{paymentId}/fail", UUID.randomUUID())
            .header("X-Account-Id", ACCOUNT)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"code\":\"X\",\"message\":\"" + "m".repeat(501) + "\"}"))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(failureFacade);
  }

  @Test
  void 결제_조회는_환불_금액과_승인_정보를_응답하고_실패_정보는_비운다() throws Exception {
    Payment payment = payment(PaymentStatus.APPROVED);
    when(service.getPayment(ACCOUNT, payment.getPaymentUuid())).thenReturn(payment);

    mockMvc.perform(get("/api/v1/payments/{paymentId}", payment.getPaymentUuid())
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.paymentId").value(payment.getPaymentUuid().toString()))
        .andExpect(jsonPath("$.data.orderId").value(ORDER.toString()))
        .andExpect(jsonPath("$.data.status").value("APPROVED"))
        .andExpect(jsonPath("$.data.amount").value(58_000))
        .andExpect(jsonPath("$.data.canceledAmount").value(0))
        .andExpect(jsonPath("$.data.method").value("카드"))
        .andExpect(jsonPath("$.data.approvedAt").value("2026-12-07T10:05:00"))
        .andExpect(jsonPath("$.data.receiptUrl").value("https://receipt/1"))
        .andExpect(jsonPath("$.data.failCode").isEmpty())
        .andExpect(jsonPath("$.data.paymentKey").doesNotExist())
        .andExpect(jsonPath("$.data.accountUuid").doesNotExist());
  }

  @Test
  void 실패한_결제는_실패_코드와_메시지를_응답한다() throws Exception {
    Payment payment = Payment.restore(1L, UUID.randomUUID(), ORDER, ACCOUNT, "머그", 58_000L,
        ORDERED_AT.plusMinutes(15), PaymentStatus.FAILED, null, 0L, null, null,
        "PAY_PROCESS_ABORTED", "결제가 중단되었습니다.", null, null, 1L);
    when(service.getPayment(ACCOUNT, payment.getPaymentUuid())).thenReturn(payment);

    mockMvc.perform(get("/api/v1/payments/{paymentId}", payment.getPaymentUuid())
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("FAILED"))
        .andExpect(jsonPath("$.data.failCode").value("PAY_PROCESS_ABORTED"))
        .andExpect(jsonPath("$.data.failMessage").value("결제가 중단되었습니다."))
        .andExpect(jsonPath("$.data.method").isEmpty());
  }

  @Test
  void 실패_상태가_아니면_저장된_실패_정보가_있어도_응답하지_않는다() throws Exception {
    Payment payment = Payment.restore(1L, UUID.randomUUID(), ORDER, ACCOUNT, "머그", 58_000L,
        ORDERED_AT.plusMinutes(15), PaymentStatus.EXPIRED, null, 0L, null, null,
        "PAY_PROCESS_ABORTED", "결제가 중단되었습니다.", null, null, 1L);
    when(service.getPayment(ACCOUNT, payment.getPaymentUuid())).thenReturn(payment);

    mockMvc.perform(get("/api/v1/payments/{paymentId}", payment.getPaymentUuid())
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("EXPIRED"))
        .andExpect(jsonPath("$.data.failCode").isEmpty())
        .andExpect(jsonPath("$.data.failMessage").isEmpty());
  }

  @Test
  void 결제_조회에서_없거나_다른_사람의_결제는_404다() throws Exception {
    UUID paymentId = UUID.randomUUID();
    when(service.getPayment(ACCOUNT, paymentId))
        .thenThrow(new BusinessException(PaymentErrorCode.PAYMENT_NOT_FOUND));

    mockMvc.perform(get("/api/v1/payments/{paymentId}", paymentId)
            .header("X-Account-Id", ACCOUNT))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("PAYMENT4040"));
  }

  private ResultActions confirm(UUID paymentId, String body) throws Exception {
    return mockMvc.perform(post("/api/v1/payments/{paymentId}/confirm", paymentId)
        .header("X-Account-Id", ACCOUNT)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body));
  }

  private static Payment payment(PaymentStatus status) {
    boolean approved = status == PaymentStatus.APPROVED;
    return Payment.restore(1L, UUID.randomUUID(), ORDER, ACCOUNT, "울 니트 외 1건", 58_000L,
        ORDERED_AT.plusMinutes(15), status, "tgen_1", 0L, approved ? "카드" : null,
        approved ? "https://receipt/1" : null,
        status == PaymentStatus.FAILED ? "REJECT_CARD_COMPANY" : null, null,
        approved ? ORDERED_AT.plusMinutes(5) : null, null, 0L);
  }
}
