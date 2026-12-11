package com.teamon5.livepick.ordercoupon.infrastructure.client.unavailable;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class UnavailableCouponClientTest {

  private static final UnavailableCouponClient CLIENT = new UnavailableCouponClient();

  @ParameterizedTest
  @MethodSource("calls")
  void 연동_전_쿠폰_호출은_502로_응답한다(ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }

  static Stream<ThrowingCallable> calls() {
    UUID id = UUID.randomUUID();
    return Stream.of(
        () -> CLIENT.quote(id, id, id, 10_000L),
        () -> CLIENT.reserve(id, id, List.of(new CouponReservation(id, id, 10_000L))),
        () -> CLIENT.release(id));
  }
}
