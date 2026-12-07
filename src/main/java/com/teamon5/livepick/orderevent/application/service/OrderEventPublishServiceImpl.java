package com.teamon5.livepick.orderevent.application.service;

import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventJson;
import com.msa.common.event.EventPayload;
import com.msa.common.event.EventTopics;
import com.teamon5.livepick.orderevent.domain.model.OutboxEvent;
import com.teamon5.livepick.orderevent.domain.repository.OutboxEventRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderEventPublishServiceImpl implements OrderEventPublishService {

  // common-event 1.4.0의 EventTopics.ORDER_EVENTS와 같은 값이다.
  static final String ORDER_EVENTS_TOPIC = EventTopics.ORDER_EVENTS;

  private final OutboxEventRepository outboxEventRepository;

  // 상태 변경 없이 이벤트만 저장되거나 그 반대가 되지 않도록 호출한 쪽 트랜잭션이 없으면 실패한다.
  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void publish(EventPayload payload) {
    EventEnvelope<EventPayload> envelope = EventEnvelope.of(payload);
    outboxEventRepository.save(OutboxEvent.create(UUID.fromString(envelope.eventId()),
        envelope.eventType(), envelope.aggregateType().name(),
        UUID.fromString(envelope.aggregateUuid()), ORDER_EVENTS_TOPIC, EventJson.toJson(envelope),
        LocalDateTime.ofInstant(envelope.occurredAt(), ZoneId.systemDefault())));
  }
}
