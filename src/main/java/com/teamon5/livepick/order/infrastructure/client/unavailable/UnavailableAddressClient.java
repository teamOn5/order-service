package com.teamon5.livepick.order.infrastructure.client.unavailable;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.client.AddressClient;
import com.teamon5.livepick.order.application.client.dto.AddressInfo;
import java.util.Optional;
import java.util.UUID;
// import org.springframework.context.annotation.Profile;
// import org.springframework.stereotype.Component;

// user-service 배송지 내부 API(US-1)가 생기면 Feign 어댑터로 바꾼다.
// 그 전까지 local이 아닌 프로필에서도 앱이 뜨도록 두고, 호출하면 502로 응답한다.
// 쿠폰 연동 테스트용 임시 변경: 고정값 구현(local 패키지)을 쓰는 동안 빈으로 등록하지 않는다.
// @Component
// @Profile("!local")
public class UnavailableAddressClient implements AddressClient {

  @Override
  public Optional<AddressInfo> findAddress(UUID accountUuid, UUID addressUuid) {
    throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }

  @Override
  public Optional<AddressInfo> findDefaultAddress(UUID accountUuid) {
    throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }
}
