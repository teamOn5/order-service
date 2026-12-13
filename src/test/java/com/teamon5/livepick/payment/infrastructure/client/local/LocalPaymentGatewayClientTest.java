package com.teamon5.livepick.payment.infrastructure.client.local;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayOutcome;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LocalPaymentGatewayClientTest {

  private final LocalPaymentGatewayClient client = new LocalPaymentGatewayClient();

  @Test
  void 접두어가_없으면_승인하고_조회와_전체_취소도_된다() {
    PaymentGatewayResult approved = client.confirm("tgen_1", UUID.randomUUID(), 58_000L,
        UUID.randomUUID());
    PaymentGatewayResult canceled = client.cancel("tgen_1", 58_000L, "고객 요청",
        UUID.randomUUID());

    assertThat(approved.outcome()).isEqualTo(PaymentGatewayOutcome.SUCCESS);
    assertThat(approved.payment().status()).isEqualTo("DONE");
    assertThat(canceled.payment().status()).isEqualTo("CANCELED");
    assertThat(client.getPayment("tgen_1").payment().balanceAmount()).isZero();
  }

  @Test
  void fail_로_시작하면_카드사_거절로_실패한다() {
    PaymentGatewayResult result = client.confirm("fail_1", UUID.randomUUID(), 58_000L,
        UUID.randomUUID());

    assertThat(result.outcome()).isEqualTo(PaymentGatewayOutcome.FAILED);
    assertThat(result.failCode()).isEqualTo("REJECT_CARD_COMPANY");
  }

  @Test
  void unknown_으로_시작하면_결과를_모르지만_조회하면_승인돼_있다() {
    PaymentGatewayResult result = client.confirm("unknown_1", UUID.randomUUID(), 58_000L,
        UUID.randomUUID());

    assertThat(result.outcome()).isEqualTo(PaymentGatewayOutcome.UNKNOWN);
    assertThat(client.getPayment("unknown_1").payment().status()).isEqualTo("DONE");
  }

  @Test
  void 승인하지_않은_결제는_조회해도_결과를_모른다() {
    assertThat(client.getPayment("none").outcome()).isEqualTo(PaymentGatewayOutcome.UNKNOWN);
  }
}
