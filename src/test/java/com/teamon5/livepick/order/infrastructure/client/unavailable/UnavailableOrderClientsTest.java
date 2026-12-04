package com.teamon5.livepick.order.infrastructure.client.unavailable;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class UnavailableOrderClientsTest {

  @ParameterizedTest
  @MethodSource("calls")
  void 연동_전_외부_호출은_502로_응답한다(ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }

  static Stream<ThrowingCallable> calls() {
    UUID id = UUID.randomUUID();
    return Stream.of(
        () -> new UnavailableProductClient().getProducts(List.of()),
        () -> new UnavailableAddressClient().findAddress(id, id),
        () -> new UnavailableAddressClient().findDefaultAddress(id),
        () -> new UnavailableStockClient().reserve(id, List.of()),
        () -> new UnavailableStockClient().release(id));
  }
}
