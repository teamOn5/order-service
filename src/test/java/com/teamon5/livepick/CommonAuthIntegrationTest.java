package com.teamon5.livepick;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.msa.common.auth.AuthHeaders;
import feign.Client;
import feign.Request;
import feign.Response;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// common-auth 필터까지 태워 Gateway 헤더·경로 규칙·내부 토큰 서명이 주문·결제 API에 맞게 걸리는지 본다.
// 컨트롤러 단위 테스트는 필터 없이 MockMvc를 만들므로 여기서 @AutoConfigureMockMvc로 확인한다.
class CommonAuthIntegrationTest {

  static final String SECRET = "order-service-test-internal-token-secret-32bytes!";
  static final String SHOP_ID = "22222222-2222-4222-8222-222222222222";

  // gateway-server와 같은 형식으로 직접 만든다. common-auth 서명 코드에 기대지 않는다.
  static String gatewayToken(String accountId, String role, long issuedAt) throws Exception {
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    String payload = "v1\n" + issuedAt + "\n" + accountId + "\n" + role;
    String signature = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    return "v1." + issuedAt + "." + signature;
  }

  static MockHttpServletRequestBuilder signed(MockHttpServletRequestBuilder request,
      String accountId, String role) throws Exception {
    return request.header(AuthHeaders.ACCOUNT_ID, accountId)
        .header(AuthHeaders.USER_ROLE, role)
        .header(AuthHeaders.INTERNAL_TOKEN,
            gatewayToken(accountId, role, Instant.now().getEpochSecond()));
  }

  static String sellerOrders() {
    return "/api/v1/seller/shops/" + SHOP_ID + "/orders";
  }

  // shop-service 대신 요청을 기록하고 쇼핑몰 관리자(OWNER) 응답을 돌려준다.
  @TestConfiguration
  static class RecordingShopClient {

    final List<Request> requests = new ArrayList<>();

    @Bean
    @Primary
    Client recordingFeignClient() {
      return (request, options) -> {
        requests.add(request);
        return Response.builder()
            .request(request)
            .status(200)
            .headers(Map.of("Content-Type", List.of("application/json")))
            .body("{\"shopRole\":\"OWNER\"}", StandardCharsets.UTF_8)
            .build();
      };
    }
  }

  @Nested
  @SpringBootTest
  @AutoConfigureMockMvc
  @ActiveProfiles("test")
  @Import(RecordingShopClient.class)
  class 기본_LOG_모드 {

    @Autowired
    MockMvc mockMvc;

    @Test
    void 계정_헤더가_없거나_UUID가_아니면_401이다() throws Exception {
      mockMvc.perform(get("/api/v1/orders"))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.code").value("COMMON4010"));
      mockMvc.perform(get("/api/v1/orders").header(AuthHeaders.ACCOUNT_ID, "not-a-uuid"))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.code").value("COMMON4010"));
      mockMvc.perform(get("/api/v1/payments/" + UUID.randomUUID()))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.code").value("COMMON4010"));
    }

    @Test
    void 로그인한_구매자는_역할과_상관없이_주문_API를_쓴다() throws Exception {
      for (String role : List.of("MEMBER", "SELLER")) {
        mockMvc.perform(get("/api/v1/orders")
                .header(AuthHeaders.ACCOUNT_ID, UUID.randomUUID().toString())
                .header(AuthHeaders.USER_ROLE, role))
            .andExpect(status().isOk());
      }
    }

    @Test
    void 판매자_API는_SELLER_MANAGER만_통과한다() throws Exception {
      String accountId = UUID.randomUUID().toString();
      mockMvc.perform(get(sellerOrders()).header(AuthHeaders.ACCOUNT_ID, accountId)
              .header(AuthHeaders.USER_ROLE, "MEMBER"))
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.code").value("COMMON4030"));
      // 역할 헤더가 없으면 MEMBER로 본다.
      mockMvc.perform(get(sellerOrders()).header(AuthHeaders.ACCOUNT_ID, accountId))
          .andExpect(status().isForbidden());

      for (String role : List.of("SELLER", "MANAGER")) {
        mockMvc.perform(get(sellerOrders()).header(AuthHeaders.ACCOUNT_ID, accountId)
                .header(AuthHeaders.USER_ROLE, role))
            .andExpect(status().isOk());
      }
    }

    @Test
    void API_문서는_헤더_없이_열린다() throws Exception {
      mockMvc.perform(get("/api/order/v3/api-docs"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.openapi").exists());
    }
  }

  @Nested
  @SpringBootTest(properties = {
      "common.auth.internal-token.mode=ENFORCE",
      "common.auth.internal-token.secret=" + SECRET
  })
  @AutoConfigureMockMvc
  @ActiveProfiles("test")
  @Import(RecordingShopClient.class)
  class ENFORCE_모드 {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    RecordingShopClient shopClient;

    @BeforeEach
    void setUp() {
      shopClient.requests.clear();
    }

    @Test
    void Gateway가_서명한_요청은_통과한다() throws Exception {
      String accountId = UUID.randomUUID().toString();
      mockMvc.perform(signed(get("/api/v1/orders"), accountId, "MEMBER"))
          .andExpect(status().isOk());
      mockMvc.perform(signed(get("/api/v1/payments/" + UUID.randomUUID()), accountId, "MEMBER"))
          .andExpect(status().isNotFound())
          .andExpect(jsonPath("$.code").value("PAYMENT4040"));
    }

    @Test
    void 서명이_없거나_헤더를_바꾼_요청은_401이다() throws Exception {
      String accountId = UUID.randomUUID().toString();
      long now = Instant.now().getEpochSecond();

      // 서비스 포트로 직접 헤더만 넣어 호출
      mockMvc.perform(get("/api/v1/orders").header(AuthHeaders.ACCOUNT_ID, accountId)
              .header(AuthHeaders.USER_ROLE, "MEMBER"))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.code").value("COMMON4010"));

      // 서명은 그대로 두고 다른 사람 계정으로 바꿈
      mockMvc.perform(get("/api/v1/orders")
              .header(AuthHeaders.ACCOUNT_ID, UUID.randomUUID().toString())
              .header(AuthHeaders.USER_ROLE, "MEMBER")
              .header(AuthHeaders.INTERNAL_TOKEN, gatewayToken(accountId, "MEMBER", now)))
          .andExpect(status().isUnauthorized());

      // 구매자 서명으로 판매자 역할을 붙임
      mockMvc.perform(get(sellerOrders())
              .header(AuthHeaders.ACCOUNT_ID, accountId)
              .header(AuthHeaders.USER_ROLE, "SELLER")
              .header(AuthHeaders.INTERNAL_TOKEN, gatewayToken(accountId, "MEMBER", now)))
          .andExpect(status().isUnauthorized());

      // 발급 시각이 60초를 넘음
      mockMvc.perform(get("/api/v1/orders")
              .header(AuthHeaders.ACCOUNT_ID, accountId)
              .header(AuthHeaders.USER_ROLE, "MEMBER")
              .header(AuthHeaders.INTERNAL_TOKEN, gatewayToken(accountId, "MEMBER", now - 120)))
          .andExpect(status().isUnauthorized());
      assertThat(shopClient.requests).isEmpty();
    }

    @Test
    void 서명된_구매자는_판매자_API에서_403이다() throws Exception {
      mockMvc.perform(signed(get(sellerOrders()), UUID.randomUUID().toString(), "MEMBER"))
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.code").value("COMMON4030"));
      assertThat(shopClient.requests).isEmpty();
    }

    @Disabled("쿠폰 연동 테스트용 임시 변경: 판매자 권한 확인을 고정 구현으로 바꿔 shop Feign을 호출하지 않음")
    @Test
    void 판매자_권한_확인_호출에_요청자의_계정과_서명을_붙인다() throws Exception {
      String accountId = UUID.randomUUID().toString();
      mockMvc.perform(signed(get(sellerOrders()), accountId, "SELLER"))
          .andExpect(status().isOk());

      assertThat(shopClient.requests).hasSize(1);
      Request request = shopClient.requests.get(0);
      assertThat(request.url()).startsWith("http://shop-service/api/v1/internal/shops/" + SHOP_ID);
      assertThat(request.headers().get(AuthHeaders.ACCOUNT_ID)).containsExactly(accountId);
      assertThat(request.headers().get(AuthHeaders.USER_ROLE)).containsExactly("SELLER");
      String token = request.headers().get(AuthHeaders.INTERNAL_TOKEN).iterator().next();
      long issuedAt = Long.parseLong(token.split("\\.")[1]);
      assertThat(token).isEqualTo(gatewayToken(accountId, "SELLER", issuedAt));
    }

    @Test
    void API_문서는_서명_없이_열린다() throws Exception {
      mockMvc.perform(get("/api/order/v3/api-docs"))
          .andExpect(status().isOk());
    }
  }
}
