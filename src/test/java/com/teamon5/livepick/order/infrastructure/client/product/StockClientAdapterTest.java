package com.teamon5.livepick.order.infrastructure.client.product;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.core.error.ErrorCode;
import com.teamon5.livepick.order.application.client.dto.ProductOptionRef;
import com.teamon5.livepick.order.application.client.dto.StockItem;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import feign.FeignException;
import feign.Request;
import feign.Response;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StockClientAdapterTest {

  private static final UUID ORDER = UUID.randomUUID();
  private static final UUID PRODUCT = UUID.randomUUID();
  private static final List<StockItem> ITEMS =
      List.of(new StockItem(new ProductOptionRef(PRODUCT, null), 2));
  private static final StockReserveRequest REQUEST = new StockReserveRequest(ORDER,
      List.of(new StockReserveRequest.Item(PRODUCT, null, 2)));

  private final StockFeignClient feignClient = mock(StockFeignClient.class);
  private final StockClientAdapter adapter = new StockClientAdapter(feignClient);

  // 쿠폰 연동 테스트용 임시 변경: 재고 API가 생기기 전까지 Feign을 호출하지 않는다.
  @Test
  void 재고_API_연동_전에는_예약과_해제를_호출하지_않는다() {
    adapter.reserve(ORDER, ITEMS);
    adapter.release(ORDER);

    verifyNoInteractions(feignClient);
  }

  @Disabled("쿠폰 연동 테스트용 임시 변경: 재고 Feign 호출을 주석 처리함")
  @Test
  void 주문_상품과_수량을_예약하고_주문_단위로_해제한다() {
    adapter.reserve(ORDER, ITEMS);
    adapter.release(ORDER);

    verify(feignClient).reserve(REQUEST);
    verify(feignClient).release(new StockReleaseRequest(ORDER));
  }

  @Disabled("쿠폰 연동 테스트용 임시 변경: 재고 Feign 호출을 주석 처리함")
  @Test
  void 예약이_409면_재고_부족이다() {
    doThrow(errorStatus(409)).when(feignClient).reserve(REQUEST);

    assertErrorCode(() -> adapter.reserve(ORDER, ITEMS), OrderErrorCode.OUT_OF_STOCK);
  }

  @Disabled("쿠폰 연동 테스트용 임시 변경: 재고 Feign 호출을 주석 처리함")
  @ParameterizedTest
  @ValueSource(ints = {400, 404, 500, 503})
  void 그_밖의_실패는_외부_서비스_오류로_바꾼다(int status) {
    doThrow(errorStatus(status)).when(feignClient).reserve(REQUEST);
    doThrow(errorStatus(status)).when(feignClient).release(new StockReleaseRequest(ORDER));

    assertErrorCode(() -> adapter.reserve(ORDER, ITEMS), CommonErrorCode.EXTERNAL_SERVICE_ERROR);
    assertErrorCode(() -> adapter.release(ORDER), CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }

  private static void assertErrorCode(ThrowingCallable callable, ErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }

  private static FeignException errorStatus(int status) {
    Request request = Request.create(Request.HttpMethod.POST, "/internal/stocks/reserve",
        Map.of(), null, StandardCharsets.UTF_8, null);
    Response response = Response.builder()
        .status(status)
        .reason("error")
        .request(request)
        .headers(Map.of())
        .build();
    return FeignException.errorStatus("StockFeignClient#reserve", response);
  }
}
