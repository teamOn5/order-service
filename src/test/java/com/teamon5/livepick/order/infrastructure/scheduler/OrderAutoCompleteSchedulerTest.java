package com.teamon5.livepick.order.infrastructure.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.order.application.service.OrderCompleteService;
import java.time.Duration;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OrderAutoCompleteSchedulerTest {

  @Test
  void 설정한_기간_이전에_배송_완료된_주문을_설정한_건수만큼_확정하도록_맡긴다() {
    OrderCompleteService service = mock(OrderCompleteService.class);
    LocalDateTime before = LocalDateTime.now();

    new OrderAutoCompleteScheduler(service, Duration.ofDays(7), 100).complete();

    ArgumentCaptor<LocalDateTime> deliveredBefore = ArgumentCaptor.forClass(LocalDateTime.class);
    verify(service).autoComplete(deliveredBefore.capture(), eq(100));
    assertThat(deliveredBefore.getValue())
        .isBetween(before.minusDays(7), LocalDateTime.now().minusDays(7));
  }
}
