package com.teamon5.livepick.ordercompensation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.order.application.service.OrderReservationService;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationAction;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationStatus;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationTarget;
import com.teamon5.livepick.ordercompensation.domain.model.OrderCompensation;
import com.teamon5.livepick.ordercompensation.domain.repository.OrderCompensationRepository;
import com.teamon5.livepick.ordercompensation.infrastructure.repository.OrderCompensationRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponReservationService;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// 여러 인스턴스의 스케줄러가 같은 건을 동시에 잡는 상황을 실제 MySQL로 확인한다.
@Import({OrderCompensationRepositoryImpl.class, OrderCompensationRetryServiceImpl.class})
class OrderCompensationRetryConcurrencyTest extends MySqlIntegrationTest {

  private static final int INSTANCE_COUNT = 10;

  @Autowired
  private OrderCompensationRepository repository;

  @Autowired
  private OrderCompensationRetryService retryService;

  @MockitoBean
  private OrderReservationService orderReservationService;

  @MockitoBean
  private OrderCouponReservationService orderCouponReservationService;

  @Test
  void 같은_건을_여러_인스턴스가_동시에_선점하면_한_곳만_성공한다() throws Exception {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    OrderCompensation due = save(CompensationTarget.COUPON, now.minusSeconds(1));
    List<Callable<Boolean>> claims = new ArrayList<>();
    for (int i = 0; i < INSTANCE_COUNT; i++) {
      claims.add(() -> {
        if (!repository.claim(due.getCompensationUuid(), now, now.plusMinutes(1))) {
          throw new IllegalStateException("선점 실패");
        }
        return true;
      });
    }

    List<Throwable> results = ConcurrentRunner.run(claims);

    assertThat(results).filteredOn(result -> result == null).hasSize(1);
    assertThat(results).filteredOn(result -> result != null).hasSize(INSTANCE_COUNT - 1);
  }

  @Test
  void 여러_스케줄러가_동시에_돌아도_같은_건의_해제는_한_번만_호출한다() throws Exception {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    OrderCompensation due = save(CompensationTarget.PRODUCT_STOCK, now.minusSeconds(1));
    List<Callable<Integer>> schedulers = new ArrayList<>();
    for (int i = 0; i < INSTANCE_COUNT; i++) {
      schedulers.add(() -> retryService.retryDue(now, 50));
    }

    assertThat(ConcurrentRunner.run(schedulers)).containsOnlyNulls();

    verify(orderReservationService, times(1)).releaseStock(due.getOrderUuid());
    assertThat(repository.findByCompensationUuid(due.getCompensationUuid()).orElseThrow()
        .getStatus()).isEqualTo(CompensationStatus.SUCCEEDED);
  }

  private OrderCompensation save(CompensationTarget target, LocalDateTime nextRetryAt) {
    UUID orderUuid = UUID.randomUUID();
    return repository.save(OrderCompensation.create(orderUuid, target,
        CompensationAction.RELEASE, "{\"orderUuid\":\"" + orderUuid + "\"}", nextRetryAt));
  }
}
