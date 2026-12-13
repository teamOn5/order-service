package com.teamon5.livepick.order.infrastructure.client.user;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.web.response.ApiResponse;
import com.teamon5.livepick.order.application.client.AddressClient;
import com.teamon5.livepick.order.application.client.dto.AddressInfo;
import feign.FeignException;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

@Component
@Profile("!local")
@RequiredArgsConstructor
public class AddressClientAdapter implements AddressClient {

  private final AddressFeignClient addressFeignClient;

  @Override
  public Optional<AddressInfo> findAddress(UUID accountUuid, UUID addressUuid) {
    return fetch(() -> addressFeignClient.getAddress(accountUuid.toString(),
        addressUuid.toString()));
  }

  @Override
  public Optional<AddressInfo> findDefaultAddress(UUID accountUuid) {
    return fetch(() -> addressFeignClient.getDefaultAddress(accountUuid.toString()));
  }

  // 없는 배송지·남의 배송지·기본 배송지 없음은 모두 404다. 주문은 이를 배송지 없음으로 처리한다.
  private Optional<AddressInfo> fetch(
      Supplier<ResponseEntity<ApiResponse<AddressInternalResponse>>> call) {
    ApiResponse<AddressInternalResponse> response;
    try {
      response = call.get().getBody();
    } catch (FeignException.NotFound e) {
      return Optional.empty();
    } catch (FeignException e) {
      throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR, e);
    }
    return Optional.ofNullable(response).map(ApiResponse::data)
        .map(AddressInternalResponse::toAddressInfo);
  }
}
