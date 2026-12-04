package com.teamon5.livepick.ordercompensation.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationAction;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationStatus;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationTarget;
import com.teamon5.livepick.ordercompensation.domain.exception.OrderCompensationErrorCode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OrderCompensationTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 10, 0);

  @Test
  void 보상_작업은_대기_상태로_만들어지고_바로_시도할_수_있다() {
    OrderCompensation compensation = compensation();

    assertThat(compensation.getStatus()).isEqualTo(CompensationStatus.PENDING);
    assertThat(compensation.getRetryCount()).isZero();
    assertThat(compensation.getNextRetryAt()).isEqualTo(NOW);
  }

  @Test
  void 요청_본문이_비어_있으면_만들_수_없다() {
    assertThatThrownBy(() -> OrderCompensation.create(UUID.randomUUID(),
        CompensationTarget.COUPON, CompensationAction.RELEASE, " ", NOW))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OrderCompensationErrorCode.INVALID_COMPENSATION_REQUEST);
  }

  @ParameterizedTest
  @CsvSource({"1, 10", "2, 20", "3, 40", "6, 320", "7, 600", "9, 600"})
  void 실패할수록_재시도_간격이_2배씩_늘고_10분을_넘지_않는다(int failures, long seconds) {
    OrderCompensation compensation = compensation();

    for (int i = 0; i < failures; i++) {
      compensation.recordFailure("timeout", NOW);
    }

    assertThat(compensation.getRetryCount()).isEqualTo(failures);
    assertThat(compensation.getNextRetryAt()).isEqualTo(NOW.plus(Duration.ofSeconds(seconds)));
    assertThat(compensation.getStatus()).isEqualTo(CompensationStatus.PENDING);
  }

  @Test
  void 열_번_실패하면_재시도를_포기한다() {
    OrderCompensation compensation = compensation();

    for (int i = 0; i < 10; i++) {
      compensation.recordFailure("e".repeat(1_100), NOW);
    }

    assertThat(compensation.getStatus()).isEqualTo(CompensationStatus.GAVE_UP);
    assertThat(compensation.getNextRetryAt()).isNull();
    assertThat(compensation.getLastError()).hasSize(1_000);
    assertThatThrownBy(() -> compensation.recordFailure("timeout", NOW))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OrderCompensationErrorCode.INVALID_COMPENSATION_STATUS_TRANSITION);
  }

  @Test
  void 성공하면_재시도_대상에서_빠진다() {
    OrderCompensation compensation = compensation();
    compensation.recordFailure("timeout", NOW);

    compensation.markSucceeded();

    assertThat(compensation.getStatus()).isEqualTo(CompensationStatus.SUCCEEDED);
    assertThat(compensation.getNextRetryAt()).isNull();
  }

  private OrderCompensation compensation() {
    return OrderCompensation.create(UUID.randomUUID(), CompensationTarget.PRODUCT_STOCK,
        CompensationAction.RELEASE, "{\"orderUuid\":\"x\"}", NOW);
  }
}
