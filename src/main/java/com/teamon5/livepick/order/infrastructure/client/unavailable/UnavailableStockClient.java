package com.teamon5.livepick.order.infrastructure.client.unavailable;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.client.StockClient;
import com.teamon5.livepick.order.application.client.dto.StockItem;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

// product-service 재고 내부 API(PR-1·PR-2)가 생기면 Feign 어댑터로 바꾼다.
// 그 전까지 local이 아닌 프로필에서도 앱이 뜨도록 두고, 호출하면 502로 응답한다.
@Component
@Profile("!local")
public class UnavailableStockClient implements StockClient {

  @Override
  public void reserve(UUID orderUuid, List<StockItem> items) {
    throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }

  @Override
  public void release(UUID orderUuid) {
    throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }
}
