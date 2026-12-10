package com.teamon5.livepick.payment.presentation.controller.docs;

// Swagger 예시 드롭다운 값. local 프로필(LocalPaymentGatewayClient)은 paymentKey 접두어로
// 토스 응답을 흉내 내므로 예시를 고르면 승인·거절·결과 확인 중을 바로 확인할 수 있다.
final class PaymentApiExamples {

  static final String ACCOUNT_ID_DESCRIPTION = "로그인 계정 ID. Gateway를 거치면 토큰의 계정으로 채워지고,"
      + " 서비스에 바로 호출할 때만 직접 넣는다. 로컬 고정 데이터는 예시에서 고른다.";

  static final String ACCOUNT_ID = "11111111-1111-4111-8111-111111111111";
  static final String OTHER_ACCOUNT_ID = "99999999-9999-4999-8999-999999999999";

  static final String CONFIRM_SUCCESS = """
      { "paymentKey": "tgen_local_0001", "amount": 58000 }
      """;

  static final String CONFIRM_REJECTED = """
      { "paymentKey": "fail_local_0001", "amount": 58000 }
      """;

  static final String CONFIRM_UNKNOWN = """
      { "paymentKey": "unknown_local_0001", "amount": 58000 }
      """;

  static final String FAIL_USER_CANCELED = """
      { "code": "PAY_PROCESS_CANCELED", "message": "사용자에 의해 결제가 취소되었습니다." }
      """;

  static final String FAIL_ABORTED = """
      { "code": "PAY_PROCESS_ABORTED", "message": "결제 진행 중 승인에 실패하여 결제가 중단되었습니다." }
      """;

  static final String FAIL_CARD_REJECTED = """
      { "code": "REJECT_CARD_COMPANY", "message": "결제 승인이 거절되었습니다." }
      """;

  private PaymentApiExamples() {
  }
}
