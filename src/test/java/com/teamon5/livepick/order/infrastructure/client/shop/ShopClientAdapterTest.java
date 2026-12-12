package com.teamon5.livepick.order.infrastructure.client.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.client.dto.DeliveryFeePolicy;
import com.teamon5.livepick.order.application.client.dto.ShopInfo;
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

class ShopClientAdapterTest {

  private static final UUID SHOP = UUID.randomUUID();

  private final ShopFeignClient feignClient = mock(ShopFeignClient.class);
  private final ShopClientAdapter adapter = new ShopClientAdapter(feignClient);

  @Test
  void 영업_중인_쇼핑몰만_주문할_수_있고_로고와_배송비는_비워_둔다() {
    when(feignClient.getShop(SHOP.toString()))
        .thenReturn(ResponseEntity.ok(new ShopInternalResponse(SHOP.toString(), "니트공방", "ACTIVE")));

    assertThat(adapter.findShop(SHOP)).contains(
        new ShopInfo(SHOP, "니트공방", null, true, DeliveryFeePolicy.NONE));
  }

  @ParameterizedTest
  @ValueSource(strings = {"PENDING", "INACTIVE", "SUSPENDED"})
  void 영업_중이_아닌_쇼핑몰은_주문할_수_없다(String status) {
    when(feignClient.getShop(SHOP.toString()))
        .thenReturn(ResponseEntity.ok(new ShopInternalResponse(SHOP.toString(), "니트공방", status)));

    assertThat(adapter.findShop(SHOP))
        .hasValueSatisfying(shop -> assertThat(shop.orderable()).isFalse());
  }

  @Test
  void 쇼핑몰이_404면_없는_쇼핑몰로_본다() {
    when(feignClient.getShop(SHOP.toString())).thenThrow(errorStatus(404));

    assertThat(adapter.findShop(SHOP)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 500, 503})
  void 그_밖의_실패는_외부_서비스_오류로_바꾼다(int status) {
    when(feignClient.getShop(SHOP.toString())).thenThrow(errorStatus(status));

    assertThatThrownBy(() -> adapter.findShop(SHOP))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }

  private static FeignException errorStatus(int status) {
    Request request = Request.create(Request.HttpMethod.GET, "/api/v1/internal/shops/" + SHOP,
        Map.of(), null, StandardCharsets.UTF_8, null);
    Response response = Response.builder()
        .status(status)
        .reason("error")
        .request(request)
        .headers(Map.of())
        .build();
    return FeignException.errorStatus("ShopFeignClient#getShop", response);
  }
}
