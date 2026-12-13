package com.teamon5.livepick.payment.application.client.dto;

// SUCCESS면 payment가 있고, FAILED·UNKNOWN이면 PG가 준 오류 코드와 메시지가 있다(타임아웃은 코드 없음).
public record PaymentGatewayResult(
    PaymentGatewayOutcome outcome,
    PaymentGatewayPayment payment,
    String failCode,
    String failMessage) {

  public static PaymentGatewayResult success(PaymentGatewayPayment payment) {
    return new PaymentGatewayResult(PaymentGatewayOutcome.SUCCESS, payment, null, null);
  }

  public static PaymentGatewayResult failed(String failCode, String failMessage) {
    return new PaymentGatewayResult(PaymentGatewayOutcome.FAILED, null, failCode, failMessage);
  }

  public static PaymentGatewayResult unknown(String failCode, String failMessage) {
    return new PaymentGatewayResult(PaymentGatewayOutcome.UNKNOWN, null, failCode, failMessage);
  }
}
