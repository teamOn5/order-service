package com.teamon5.livepick.payment.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.infrastructure.client.local.LocalPaymentGatewayClient;
import com.teamon5.livepick.payment.infrastructure.client.toss.TossPaymentsClient;
import com.teamon5.livepick.payment.infrastructure.client.toss.TossPaymentsConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class PaymentGatewayProfileTest {

  // 타임아웃 설정("3s")을 Duration으로 바꾸려면 Boot 변환기가 필요하다.
  private final ApplicationContextRunner runner = new ApplicationContextRunner()
      .withInitializer(context -> context.getBeanFactory()
          .setConversionService(ApplicationConversionService.getSharedInstance()))
      .withUserConfiguration(LocalPaymentGatewayClient.class, TossPaymentsConfig.class,
          TossPaymentsClient.class)
      .withPropertyValues("payment.toss.base-url=https://api.tosspayments.com",
          "payment.toss.secret-key=test_gsk_profile", "payment.toss.connect-timeout=3s",
          "payment.toss.read-timeout=30s");

  @Test
  void local_프로필은_대체_구현을_쓴다() {
    runner.withPropertyValues("spring.profiles.active=local")
        .run(context -> assertThat(context).getBean(PaymentGatewayClient.class)
            .isInstanceOf(LocalPaymentGatewayClient.class));
  }

  @Test
  void local과_toss_프로필이면_토스를_쓴다() {
    runner.withPropertyValues("spring.profiles.active=local,toss")
        .run(context -> assertThat(context).getBean(PaymentGatewayClient.class)
            .isInstanceOf(TossPaymentsClient.class));
  }

  @Test
  void local이_아닌_프로필은_토스를_쓴다() {
    runner.withPropertyValues("spring.profiles.active=prod")
        .run(context -> assertThat(context).getBean(PaymentGatewayClient.class)
            .isInstanceOf(TossPaymentsClient.class));
  }
}
