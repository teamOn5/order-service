package com.teamon5.livepick.order.infrastructure.client.product;

// import com.msa.common.core.error.BusinessException;
// import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.client.StockClient;
import com.teamon5.livepick.order.application.client.dto.StockItem;
// import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
// import feign.FeignException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!local")
@RequiredArgsConstructor
public class StockClientAdapter implements StockClient {

  private final StockFeignClient stockFeignClient;

  // 쿠폰 연동 테스트용 임시 변경: product-service 재고 API(PR-2)가 생기기 전까지 호출하지 않는다.
  @Override
  public void reserve(UUID orderUuid, List<StockItem> items) {
    // try {
    //   stockFeignClient.reserve(StockReserveRequest.of(orderUuid, items));
    // } catch (FeignException.Conflict e) {
    //   throw new BusinessException(OrderErrorCode.OUT_OF_STOCK, e);
    // } catch (FeignException e) {
    //   throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR, e);
    // }
  }

  @Override
  public void release(UUID orderUuid) {
    // try {
    //   stockFeignClient.release(new StockReleaseRequest(orderUuid));
    // } catch (FeignException e) {
    //   throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR, e);
    // }
  }
}
