package com.teamon5.livepick.order.infrastructure.client.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import feign.FeignException;
import feign.Request;
import feign.Response;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.ResponseEntity;

class ShopAuthorizationClientAdapterTest {

  private static final UUID SHOP = UUID.randomUUID();
  private static final UUID ACCOUNT = UUID.randomUUID();

  private final ShopFeignClient feignClient = mock(ShopFeignClient.class);
  private final ShopAuthorizationClientAdapter adapter =
      new ShopAuthorizationClientAdapter(feignClient);

  @ParameterizedTest
  @ValueSource(strings = {"OWNER", "STAFF", "MEMBER"})
  void 쇼핑몰_관리자면_역할을_그대로_돌려준다(String role) {
    when(feignClient.getAdminPermission(SHOP.toString(), ACCOUNT.toString()))
        .thenReturn(ResponseEntity.ok(new ShopPermissionResponse(role)));

    assertThat(adapter.findShopRole(SHOP, ACCOUNT)).contains(role);
  }

  @Test
  void 역할이_비어_있으면_관리자가_아니다() {
    when(feignClient.getAdminPermission(SHOP.toString(), ACCOUNT.toString()))
        .thenReturn(ResponseEntity.ok(new ShopPermissionResponse(null)));

    assertThat(adapter.findShopRole(SHOP, ACCOUNT)).isEmpty();

    when(feignClient.getAdminPermission(SHOP.toString(), ACCOUNT.toString()))
        .thenReturn(ResponseEntity.ok(new ShopPermissionResponse(" ")));

    assertThat(adapter.findShopRole(SHOP, ACCOUNT)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(ints = {403, 404})
  void 권한이_없거나_쇼핑몰이_없으면_관리자가_아니다(int status) {
    when(feignClient.getAdminPermission(SHOP.toString(), ACCOUNT.toString()))
        .thenThrow(errorStatus(status));

    assertThat(adapter.findShopRole(SHOP, ACCOUNT)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 401, 500, 503})
  void 그_밖의_실패는_외부_서비스_오류로_바꾼다(int status) {
    when(feignClient.getAdminPermission(SHOP.toString(), ACCOUNT.toString()))
        .thenThrow(errorStatus(status));

    assertThatThrownBy(() -> adapter.findShopRole(SHOP, ACCOUNT))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }

  private static FeignException errorStatus(int status) {
    Request request = Request.create(Request.HttpMethod.GET,
        "/api/v1/internal/shops/" + SHOP + "/admins/" + ACCOUNT + "/permissions",
        Map.of(), null, StandardCharsets.UTF_8, null);
    Response response = Response.builder()
        .status(status)
        .reason("error")
        .request(request)
        .headers(Map.of())
        .build();
    return FeignException.errorStatus("ShopFeignClient#getAdminPermission", response);
  }
}
