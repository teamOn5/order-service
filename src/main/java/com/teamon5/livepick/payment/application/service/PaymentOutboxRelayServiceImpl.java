package com.teamon5.livepick.payment.application.service;

import com.teamon5.livepick.payment.application.client.PaymentEventSender;
import com.teamon5.livepick.payment.domain.enums.PaymentOutboxStatus;
import com.teamon5.livepick.payment.domain.model.PaymentOutboxEvent;
import com.teamon5.livepick.payment.domain.repository.PaymentOutboxEventRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// Kafka 전송 중에는 트랜잭션·락을 잡지 않는다. 선점과 결과 저장은 각각 짧은 트랜잭션으로 한다.
// 선점한 인스턴스가 결과를 저장하지 못하고 죽으면 임대가 끝난 뒤 다른 인스턴스가 다시 보낸다.
// 그래서 드물게 같은 이벤트가 두 번 갈 수 있고, 구독자(order)는 eventId로 중복을 거른다.
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentOutboxRelayServiceImpl implements PaymentOutboxRelayService {

  // 전송 한 건이 걸릴 수 있는 최대 시간(메타데이터 대기 max.block.ms 기본 60초 + 응답 대기 10초)보다
  // 길게 두어, 응답을 기다리는 동안 다른 인스턴스가 같은 건을 잡지 않게 한다.
  static final Duration CLAIM_LEASE = Duration.ofMinutes(2);

  private final PaymentOutboxEventRepository paymentOutboxEventRepository;
  private final PaymentEventSender paymentEventSender;

  @Override
  public int relayDue(LocalDateTime now, int batchSize) {
    int processed = 0;
    for (PaymentOutboxEvent event : paymentOutboxEventRepository.findDue(now, batchSize)) {
      if (paymentOutboxEventRepository.claim(event.getEventId(), now, now.plus(CLAIM_LEASE))) {
        relay(event, now);
        processed++;
      }
    }
    return processed;
  }

  private void relay(PaymentOutboxEvent event, LocalDateTime now) {
    try {
      paymentEventSender.send(event.getTopic(), event.getAggregateUuid().toString(),
          event.getPayload());
      event.markPublished(now);
    } catch (RuntimeException e) {
      event.recordFailure(failureMessage(e), now);
      logFailure(event, e);
    }
    paymentOutboxEventRepository.save(event);
  }

  private static String failureMessage(RuntimeException e) {
    Throwable cause = e.getCause() == null ? e : e.getCause();
    return cause.getClass().getSimpleName() + ": " + cause.getMessage();
  }

  private static void logFailure(PaymentOutboxEvent event, RuntimeException e) {
    if (event.getStatus() == PaymentOutboxStatus.FAILED) {
      log.error("결제 Outbox 발행 재시도 횟수 초과, 운영자 확인 필요. eventId={}, eventType={},"
          + " aggregateUuid={}", event.getEventId(), event.getEventType(),
          event.getAggregateUuid(), e);
      return;
    }
    log.warn("결제 Outbox 발행 실패. eventId={}, retryCount={}, nextRetryAt={}",
        event.getEventId(), event.getRetryCount(), event.getNextRetryAt(), e);
  }
}
