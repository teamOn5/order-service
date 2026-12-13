package com.teamon5.livepick.payment.infrastructure.client.toss;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayOutcome;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment.PaymentGatewayCancel;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

class TossPaymentsClientTest {

  private static final String BASE_URL = "https://api.tosspayments.test";
  private static final String SECRET_KEY = "test_sk_local";
  private static final String PAYMENT_KEY = "tgen_20261207100500abcd";
  private static final UUID PAYMENT_UUID = UUID.randomUUID();
  private static final UUID IDEMPOTENCY_KEY = UUID.randomUUID();

  private final RestClient.Builder builder = TossPaymentsConfig.builder(BASE_URL, SECRET_KEY);
  private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
  private final TossPaymentsClient client = new TossPaymentsClient(builder.build());

  @Test
  void 승인은_시크릿_키_인증과_멱등키로_요청하고_응답을_결제_결과로_바꾼다() {
    server.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Authorization", "Basic " + Base64.getEncoder()
            .encodeToString((SECRET_KEY + ":").getBytes(StandardCharsets.UTF_8))))
        .andExpect(header("Idempotency-Key", IDEMPOTENCY_KEY.toString()))
        .andExpect(content().json("{\"paymentKey\":\"" + PAYMENT_KEY + "\",\"orderId\":\""
            + PAYMENT_UUID + "\",\"amount\":58000}", true))
        .andRespond(withSuccess(payment("DONE", 58_000L, null), MediaType.APPLICATION_JSON));

    PaymentGatewayResult result = client.confirm(PAYMENT_KEY, PAYMENT_UUID, 58_000L,
        IDEMPOTENCY_KEY);

    assertThat(result.outcome()).isEqualTo(PaymentGatewayOutcome.SUCCESS);
    PaymentGatewayPayment payment = result.payment();
    assertThat(payment.paymentKey()).isEqualTo(PAYMENT_KEY);
    assertThat(payment.lastTransactionKey()).isEqualTo("txkey1");
    assertThat(payment.orderId()).isEqualTo(PAYMENT_UUID.toString());
    assertThat(payment.status()).isEqualTo("DONE");
    assertThat(payment.method()).isEqualTo("카드");
    assertThat(payment.totalAmount()).isEqualTo(58_000L);
    assertThat(payment.balanceAmount()).isEqualTo(58_000L);
    assertThat(payment.approvedAt()).isEqualTo(LocalDateTime.ofInstant(
        OffsetDateTime.parse("2026-12-07T10:05:00+09:00").toInstant(), ZoneId.systemDefault()));
    assertThat(payment.receiptUrl()).isEqualTo("https://dashboard.tosspayments.com/receipt/1");
    assertThat(payment.cancels()).isEmpty();
    server.verify();
  }

  @ParameterizedTest
  @CsvSource({"403, REJECT_CARD_COMPANY", "403, REJECT_CARD_PAYMENT",
      "400, INVALID_CARD_NUMBER", "404, NOT_FOUND_PAYMENT_SESSION"})
  void 사용자_결제가_확실히_안_된_거절_코드는_실패로_확정한다(int status, String code) {
    respondConfirm(status, code);

    PaymentGatewayResult result = confirm();

    assertThat(result.outcome()).isEqualTo(PaymentGatewayOutcome.FAILED);
    assertThat(result.failCode()).isEqualTo(code);
    assertThat(result.failMessage()).isEqualTo("토스 메시지");
  }

  @ParameterizedTest
  @CsvSource({"400, ALREADY_PROCESSED_PAYMENT", "401, UNAUTHORIZED_KEY",
      "400, INVALID_API_KEY", "400, PROVIDER_ERROR", "400, NEW_UNLISTED_CODE",
      "500, FAILED_INTERNAL_SYSTEM_PROCESSING", "500, REJECT_CARD_COMPANY"})
  void 거절_코드가_아니거나_5xx면_결과를_모른다(int status, String code) {
    respondConfirm(status, code);

    PaymentGatewayResult result = confirm();

    assertThat(result.outcome()).isEqualTo(PaymentGatewayOutcome.UNKNOWN);
    assertThat(result.failCode()).isEqualTo(code);
  }

  @Test
  void 응답을_기다리다_시간이_지나면_결과를_모른다() {
    server.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
        .andRespond(withException(new SocketTimeoutException("Read timed out")));

    PaymentGatewayResult result = confirm();

    assertThat(result.outcome()).isEqualTo(PaymentGatewayOutcome.UNKNOWN);
    assertThat(result.failCode()).isNull();
  }

  @Test
  void JSON이_아닌_오류_응답도_결과를_모르는_것으로_다룬다() {
    server.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
        .andRespond(withStatus(HttpStatus.BAD_GATEWAY).contentType(MediaType.TEXT_HTML)
            .body("<html>Bad Gateway</html>"));

    PaymentGatewayResult result = confirm();

    assertThat(result.outcome()).isEqualTo(PaymentGatewayOutcome.UNKNOWN);
    assertThat(result.failCode()).isNull();
  }

  @Test
  void 취소는_사유와_금액을_멱등키로_요청하고_취소_내역을_돌려준다() {
    server.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY + "/cancel"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Idempotency-Key", IDEMPOTENCY_KEY.toString()))
        .andExpect(content().json(
            "{\"cancelReason\":\"고객 요청\",\"cancelAmount\":58000}", true))
        .andRespond(withSuccess(payment("CANCELED", 0L,
                "[{\"transactionKey\":\"tx1\",\"cancelAmount\":58000,"
                    + "\"canceledAt\":\"2026-12-07T11:00:00+09:00\",\"cancelStatus\":\"DONE\","
                    + "\"cancelReason\":\"고객 요청\"}]"),
            MediaType.APPLICATION_JSON));

    PaymentGatewayResult result = client.cancel(PAYMENT_KEY, 58_000L, "고객 요청",
        IDEMPOTENCY_KEY);

    assertThat(result.outcome()).isEqualTo(PaymentGatewayOutcome.SUCCESS);
    assertThat(result.payment().status()).isEqualTo("CANCELED");
    assertThat(result.payment().balanceAmount()).isZero();
    assertThat(result.payment().cancels()).containsExactly(new PaymentGatewayCancel("tx1",
        58_000L, LocalDateTime.ofInstant(
            OffsetDateTime.parse("2026-12-07T11:00:00+09:00").toInstant(),
            ZoneId.systemDefault()), "DONE"));
    server.verify();
  }

  @ParameterizedTest
  @CsvSource({"403, NOT_CANCELABLE_PAYMENT, FAILED", "403, EXCEED_MAX_REFUND_DUE, FAILED",
      "400, ALREADY_CANCELED_PAYMENT, UNKNOWN", "403, REJECT_CARD_COMPANY, UNKNOWN",
      "500, FAILED_REFUND_PROCESS, UNKNOWN"})
  void 취소는_취소_거절_코드만_실패로_확정한다(int status, String code,
      PaymentGatewayOutcome outcome) {
    server.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY + "/cancel"))
        .andRespond(error(status, code));

    PaymentGatewayResult result = client.cancel(PAYMENT_KEY, 58_000L, "고객 요청",
        IDEMPOTENCY_KEY);

    assertThat(result.outcome()).isEqualTo(outcome);
    assertThat(result.failCode()).isEqualTo(code);
  }

  @Test
  void 조회는_paymentKey로_결제를_가져온다() {
    server.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(payment("DONE", 58_000L, null), MediaType.APPLICATION_JSON));

    PaymentGatewayResult result = client.getPayment(PAYMENT_KEY);

    assertThat(result.outcome()).isEqualTo(PaymentGatewayOutcome.SUCCESS);
    assertThat(result.payment().status()).isEqualTo("DONE");
  }

  @ParameterizedTest
  @CsvSource({"404, NOT_FOUND_PAYMENT", "404, NOT_FOUND_PAYMENT_SESSION",
      "403, NOT_CANCELABLE_PAYMENT"})
  void 조회_오류는_거절_코드여도_실패로_확정하지_않는다(int status, String code) {
    server.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY))
        .andRespond(error(status, code));

    PaymentGatewayResult result = client.getPayment(PAYMENT_KEY);

    assertThat(result.outcome()).isEqualTo(PaymentGatewayOutcome.UNKNOWN);
    assertThat(result.failCode()).isEqualTo(code);
  }

  private PaymentGatewayResult confirm() {
    return client.confirm(PAYMENT_KEY, PAYMENT_UUID, 58_000L, IDEMPOTENCY_KEY);
  }

  private void respondConfirm(int status, String code) {
    server.expect(requestTo(BASE_URL + "/v1/payments/confirm")).andRespond(error(status, code));
  }

  private static ResponseCreator error(int status,
      String code) {
    return withStatus(HttpStatus.valueOf(status)).contentType(MediaType.APPLICATION_JSON)
        .body("{\"code\":\"" + code + "\",\"message\":\"토스 메시지\"}");
  }

  private static String payment(String status, long balanceAmount, String cancels) {
    return "{\"mId\":\"tvivarepublica\",\"paymentKey\":\"" + PAYMENT_KEY + "\","
        + "\"lastTransactionKey\":\"txkey1\",\"orderId\":\"" + PAYMENT_UUID + "\",\"orderName\":\"울 니트 외 1건\","
        + "\"status\":\"" + status + "\",\"method\":\"카드\",\"totalAmount\":58000,"
        + "\"balanceAmount\":" + balanceAmount + ","
        + "\"approvedAt\":\"2026-12-07T10:05:00+09:00\","
        + "\"receipt\":{\"url\":\"https://dashboard.tosspayments.com/receipt/1\"},"
        + "\"card\":{\"issuerCode\":\"61\",\"number\":\"12345678****000*\"},"
        + "\"cancels\":" + cancels + "}";
  }
}
