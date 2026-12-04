package com.teamon5.livepick.ordercompensation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.ordercompensation.domain.enums.CompensationAction;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationStatus;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationTarget;
import com.teamon5.livepick.ordercompensation.domain.model.OrderCompensation;
import com.teamon5.livepick.ordercompensation.domain.repository.OrderCompensationRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderCompensationCommandServiceImplTest {

  private static final UUID ORDER = UUID.randomUUID();

  @Mock
  private OrderCompensationRepository repository;

  @InjectMocks
  private OrderCompensationCommandServiceImpl compensationService;

  @Captor
  private ArgumentCaptor<OrderCompensation> saved;

  @BeforeEach
  void setUp() {
    given(repository.save(any())).willAnswer(call -> call.getArgument(0));
  }

  @Test
  void 재고_해제_실패를_바로_재시도할_대상으로_기록한다() {
    compensationService.recordStockReleaseFailure(ORDER);

    verify(repository).save(saved.capture());
    OrderCompensation compensation = saved.getValue();
    assertThat(compensation.getOrderUuid()).isEqualTo(ORDER);
    assertThat(compensation.getTargetService()).isEqualTo(CompensationTarget.PRODUCT_STOCK);
    assertThat(compensation.getAction()).isEqualTo(CompensationAction.RELEASE);
    assertThat(compensation.getRequestPayload()).isEqualTo("{\"orderUuid\":\"" + ORDER + "\"}");
    assertThat(compensation.getStatus()).isEqualTo(CompensationStatus.PENDING);
    assertThat(compensation.getNextRetryAt()).isNotNull();
  }

  @Test
  void 쿠폰_해제_실패는_쿠폰_대상으로_기록한다() {
    compensationService.recordCouponReleaseFailure(ORDER);

    verify(repository).save(saved.capture());
    assertThat(saved.getValue().getTargetService()).isEqualTo(CompensationTarget.COUPON);
  }
}
