package com.teamon5.livepick.order.infrastructure.client.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.web.response.ApiResponse;
import com.teamon5.livepick.order.application.client.dto.AddressInfo;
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

class AddressClientAdapterTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID ADDRESS = UUID.randomUUID();

  private final AddressFeignClient feignClient = mock(AddressFeignClient.class);
  private final AddressClientAdapter adapter = new AddressClientAdapter(feignClient);

  @Test
  void 배송지를_주문용_배송지로_바꾼다() {
    when(feignClient.getAddress(ACCOUNT.toString(), ADDRESS.toString()))
        .thenReturn(ResponseEntity.ok(ApiResponse.ok(home())));

    assertThat(adapter.findAddress(ACCOUNT, ADDRESS)).contains(new AddressInfo(ADDRESS, "집",
        "홍길동", "01012345678", "06236", "서울특별시 강남구 테헤란로 1", "101호"));
  }

  @Test
  void 기본_배송지를_조회한다() {
    when(feignClient.getDefaultAddress(ACCOUNT.toString()))
        .thenReturn(ResponseEntity.ok(ApiResponse.ok(home())));

    assertThat(adapter.findDefaultAddress(ACCOUNT))
        .hasValueSatisfying(address -> assertThat(address.addressUuid()).isEqualTo(ADDRESS));
  }

  @Test
  void 배송지가_404면_없는_배송지로_본다() {
    when(feignClient.getAddress(ACCOUNT.toString(), ADDRESS.toString()))
        .thenThrow(errorStatus(404));
    when(feignClient.getDefaultAddress(ACCOUNT.toString())).thenThrow(errorStatus(404));

    assertThat(adapter.findAddress(ACCOUNT, ADDRESS)).isEmpty();
    assertThat(adapter.findDefaultAddress(ACCOUNT)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 401, 500, 503})
  void 그_밖의_실패는_외부_서비스_오류로_바꾼다(int status) {
    when(feignClient.getDefaultAddress(ACCOUNT.toString())).thenThrow(errorStatus(status));

    assertThatThrownBy(() -> adapter.findDefaultAddress(ACCOUNT))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }

  private static AddressInternalResponse home() {
    return new AddressInternalResponse(ADDRESS.toString(), "집", "홍길동", "01012345678",
        "06236", "서울특별시 강남구 테헤란로 1", "101호");
  }

  private static FeignException errorStatus(int status) {
    Request request = Request.create(Request.HttpMethod.GET,
        "/internal/users/" + ACCOUNT + "/addresses/default", Map.of(), null,
        StandardCharsets.UTF_8, null);
    Response response = Response.builder()
        .status(status)
        .reason("error")
        .request(request)
        .headers(Map.of())
        .build();
    return FeignException.errorStatus("AddressFeignClient#getDefaultAddress", response);
  }
}
