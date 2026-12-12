package com.teamon5.livepick.order.infrastructure.client.unavailable;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.client.ProductClient;
import com.teamon5.livepick.order.application.client.dto.ProductInfo;
import com.teamon5.livepick.order.application.client.dto.ProductOptionRef;
import java.util.List;
// import org.springframework.context.annotation.Profile;
// import org.springframework.stereotype.Component;

// product-service 상품 조회 내부 API(PR-3·PR-4)가 생기면 Feign 어댑터로 바꾼다.
// 그 전까지 local이 아닌 프로필에서도 앱이 뜨도록 두고, 호출하면 502로 응답한다.
// 쿠폰 연동 테스트용 임시 변경: 고정값 구현(local 패키지)을 쓰는 동안 빈으로 등록하지 않는다.
// @Component
// @Profile("!local")
public class UnavailableProductClient implements ProductClient {

  @Override
  public List<ProductInfo> getProducts(List<ProductOptionRef> refs) {
    throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }
}
