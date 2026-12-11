package com.teamon5.livepick.order.infrastructure.client.shop;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.client.ShopClient;
import com.teamon5.livepick.order.application.client.dto.DeliveryFeePolicy;
import com.teamon5.livepick.order.application.client.dto.ShopInfo;
import feign.FeignException;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
// import org.springframework.context.annotation.Profile;
// import org.springframework.stereotype.Component;

// 쿠폰 연동 테스트용 임시 변경: 고정값 구현(local 패키지)을 쓰는 동안 빈으로 등록하지 않는다.
// @Component
// @Profile("!local")
@RequiredArgsConstructor
public class ShopClientAdapter implements ShopClient {

  private static final String ORDERABLE_STATUS = "ACTIVE";

  private final ShopFeignClient shopFeignClient;

  // shop-service 응답에는 로고와 배송비 정책이 아직 없어 null·NONE으로 채운다(SH-1·SH-2).
  @Override
  public Optional<ShopInfo> findShop(UUID shopUuid) {
    ShopInternalResponse response;
    try {
      response = shopFeignClient.getShop(shopUuid.toString()).getBody();
    } catch (FeignException.NotFound e) {
      return Optional.empty();
    } catch (FeignException e) {
      throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR, e);
    }
    return Optional.of(new ShopInfo(shopUuid, response.shopName(), null,
        ORDERABLE_STATUS.equals(response.shopStatus()), DeliveryFeePolicy.NONE));
  }
}
