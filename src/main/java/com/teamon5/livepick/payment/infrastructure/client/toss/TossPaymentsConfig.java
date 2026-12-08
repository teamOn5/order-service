package com.teamon5.livepick.payment.infrastructure.client.toss;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@Profile("!local | toss")
public class TossPaymentsConfig {

  public static final String REST_CLIENT = "tossPaymentsRestClient";

  @Bean(REST_CLIENT)
  public RestClient tossPaymentsRestClient(
      @Value("${payment.toss.base-url}") String baseUrl,
      @Value("${payment.toss.secret-key}") String secretKey,
      @Value("${payment.toss.connect-timeout}") Duration connectTimeout,
      @Value("${payment.toss.read-timeout}") Duration readTimeout) {
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(connectTimeout);
    requestFactory.setReadTimeout(readTimeout);
    return builder(baseUrl, secretKey).requestFactory(requestFactory).build();
  }

  // 키가 없으면 모든 결제가 UNKNOWN으로 쌓이므로 기동 시점에 막는다.
  static RestClient.Builder builder(String baseUrl, String secretKey) {
    if (secretKey == null || secretKey.isBlank()) {
      throw new IllegalStateException("TOSS_PAYMENTS_SECRET_KEY 환경변수가 필요합니다.");
    }
    return RestClient.builder()
        .baseUrl(baseUrl)
        .defaultHeader(HttpHeaders.AUTHORIZATION, basicAuth(secretKey));
  }

  // 토스는 시크릿 키 뒤에 ':'를 붙여 Base64로 인코딩한 값을 요구한다.
  private static String basicAuth(String secretKey) {
    return "Basic " + Base64.getEncoder()
        .encodeToString((secretKey + ":").getBytes(StandardCharsets.UTF_8));
  }
}
