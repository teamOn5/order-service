package com.teamon5.livepick.payment.application.service;

import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventJson;
import com.msa.common.event.EventPayload;
import com.teamon5.livepick.payment.domain.model.PaymentOutboxEvent;
import com.teamon5.livepick.payment.domain.repository.PaymentOutboxEventRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentEventPublishServiceImpl implements PaymentEventPublishService {

  // common-event에 EventTopics.PAYMENT_EVENTS가 생기면 P-15에서 그 상수로 바꾼다.
  static final String PAYMENT_EVENTS_TOPIC = "payment.events";

  private final PaymentOutboxEventRepository paymentOutboxEventRepository;

  // 상태 변경 없이 이벤트만 저장되거나 그 반대가 되지 않도록 호출한 쪽 트랜잭션이 없으면 실패한다.
  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void publish(EventPayload payload) {
    EventEnvelope<EventPayload> envelope = EventEnvelope.of(payload);
    paymentOutboxEventRepository.save(PaymentOutboxEvent.create(
        UUID.fromString(envelope.eventId()), envelope.eventType(),
        envelope.aggregateType().name(), UUID.fromString(envelope.aggregateUuid()),
        PAYMENT_EVENTS_TOPIC, EventJson.toJson(envelope),
        LocalDateTime.ofInstant(envelope.occurredAt(), ZoneId.systemDefault())));
  }
}
