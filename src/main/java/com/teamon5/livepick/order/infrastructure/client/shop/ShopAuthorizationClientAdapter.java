package com.teamon5.livepick.order.infrastructure.client.shop;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.client.ShopAuthorizationClient;
import feign.FeignException;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!local")
@RequiredArgsConstructor
public class ShopAuthorizationClientAdapter implements ShopAuthorizationClient {

  private final ShopFeignClient shopFeignClient;

  // 관리자가 아니거나 쇼핑몰이 없으면 shop-service가 403·404로 응답한다. 둘 다 권한 없음으로 본다.
  @Override
  public Optional<String> findShopRole(UUID shopUuid, UUID accountUuid) {
    ShopPermissionResponse response;
    try {
      response = shopFeignClient.getAdminPermission(shopUuid.toString(), accountUuid.toString())
          .getBody();
    } catch (FeignException.NotFound | FeignException.Forbidden e) {
      return Optional.empty();
    } catch (FeignException e) {
      throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR, e);
    }
    return Optional.ofNullable(response).map(ShopPermissionResponse::shopRole)
        .filter(role -> !role.isBlank());
  }
}
