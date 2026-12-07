package com.teamon5.livepick.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.teamon5.livepick.payment.application.client.PaymentEventSender;
import com.teamon5.livepick.payment.domain.enums.PaymentOutboxStatus;
import com.teamon5.livepick.payment.domain.model.PaymentOutboxEvent;
import com.teamon5.livepick.payment.domain.repository.PaymentOutboxEventRepository;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentOutboxEventRepositoryImpl;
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

// 여러 인스턴스의 릴레이가 같은 건을 동시에 잡는 상황을 실제 MySQL로 확인한다.
@Import({PaymentOutboxRelayServiceImpl.class, PaymentOutboxEventRepositoryImpl.class})
class PaymentOutboxRelayConcurrencyTest extends MySqlIntegrationTest {

  private static final int INSTANCE_COUNT = 10;

  @Autowired
  private PaymentOutboxEventRepository repository;

  @Autowired
  private PaymentOutboxRelayService relayService;

  @MockitoBean
  private PaymentEventSender sender;

  @Test
  void 같은_건을_여러_인스턴스가_동시에_선점하면_한_곳만_성공한다() throws Exception {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    PaymentOutboxEvent due = save(now.minusSeconds(1));
    List<Callable<Boolean>> claims = new ArrayList<>();
    for (int i = 0; i < INSTANCE_COUNT; i++) {
      claims.add(() -> {
        if (!repository.claim(due.getEventId(), now, now.plusMinutes(2))) {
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
  void 여러_릴레이가_동시에_돌아도_같은_건은_한_번만_보낸다() throws Exception {
    LocalDateTime now = LocalDateTime.now().withNano(0);
    PaymentOutboxEvent due = save(now.minusSeconds(1));
    List<Callable<Integer>> relays = new ArrayList<>();
    for (int i = 0; i < INSTANCE_COUNT; i++) {
      relays.add(() -> relayService.relayDue(now, 1_000));
    }

    assertThat(ConcurrentRunner.run(relays)).containsOnlyNulls();

    verify(sender, times(1)).send(any(), eq(due.getAggregateUuid().toString()), any());
    assertThat(repository.findByEventId(due.getEventId()).orElseThrow().getStatus())
        .isEqualTo(PaymentOutboxStatus.PUBLISHED);
  }

  private PaymentOutboxEvent save(LocalDateTime nextRetryAt) {
    UUID eventId = UUID.randomUUID();
    return repository.save(PaymentOutboxEvent.create(eventId, "PaymentApproved", "PAYMENT",
        UUID.randomUUID(), "payment.events", "{\"eventId\": \"" + eventId + "\"}",
        nextRetryAt));
  }
}
