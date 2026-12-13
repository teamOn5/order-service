package com.teamon5.livepick.payment.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.EventErrorCode;
import com.msa.common.event.EventJson;
import com.msa.common.event.order.OrderCancelRequestedEvent;
import com.msa.common.event.order.OrderCreatedEvent;
import com.msa.common.event.order.OrderEventType;
import com.teamon5.livepick.payment.application.dto.PaymentCancelCommand;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.repository.PaymentProcessedEventRepository;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 처리 기록과 결제 생성·취소를 한 트랜잭션으로 묶는다.
// 같은 주문의 결제가 동시에 저장돼 유니크 위반이 나면 처리 기록도 롤백되고,
// Kafka가 다시 처리할 때 이미 있는 결제를 찾아 건너뛴다.
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderEventServiceImpl implements OrderEventService {

  private final PaymentProcessedEventRepository paymentProcessedEventRepository;
  private static final Set<String> HANDLED_TYPES =
      Set.of(OrderEventType.CREATED, OrderEventType.CANCEL_REQUESTED);

  private final PaymentRepository paymentRepository;
  private final PaymentCancelService paymentCancelService;

  @Override
  @Transactional
  public void handle(String message) {
    String eventType = EventJson.readEventType(message);
    if (!HANDLED_TYPES.contains(eventType)) {
      log.debug("처리하지 않는 주문 이벤트입니다. eventType={}", eventType);
      return;
    }
    UUID eventId = uuid(EventJson.readEventId(message), "eventId");
    if (!paymentProcessedEventRepository.markProcessed(eventId, eventType)) {
      log.info("이미 처리한 주문 이벤트입니다. eventId={}, eventType={}", eventId, eventType);
      return;
    }
    if (OrderEventType.CREATED.equals(eventType)) {
      createReady(EventJson.fromJson(message, OrderCreatedEvent.class).payload());
      return;
    }
    cancel(EventJson.fromJson(message, OrderCancelRequestedEvent.class).payload());
  }

  private void createReady(OrderCreatedEvent event) {
    UUID orderUuid = uuid(event.orderUuid(), "orderUuid");
    if (paymentRepository.findByOrderUuid(orderUuid).isPresent()) {
      log.info("이미 결제가 있는 주문입니다. orderUuid={}", orderUuid);
      return;
    }
    paymentRepository.save(Payment.create(orderUuid, uuid(event.accountUuid(), "accountUuid"),
        event.orderName(), event.finalPaymentAmount(), time(event.orderedAt(), "orderedAt")));
  }

  private void cancel(OrderCancelRequestedEvent event) {
    paymentCancelService.cancel(new PaymentCancelCommand(uuid(event.orderUuid(), "orderUuid"),
        uuid(event.cancelRequestUuid(), "cancelRequestUuid"), event.cancelType(),
        uuids(event.orderItemUuids()), event.refundAmount(), event.reason()),
        LocalDateTime.now());
  }

  private static List<UUID> uuids(List<String> values) {
    if (values == null) {
      throw new BusinessException(EventErrorCode.EVENT_DESERIALIZE_FAILED,
          "orderItemUuids 가 없습니다.");
    }
    return values.stream().map(value -> uuid(value, "orderItemUuids")).toList();
  }

  private static UUID uuid(String value, String field) {
    try {
      return UUID.fromString(value);
    } catch (IllegalArgumentException | NullPointerException e) {
      throw new BusinessException(EventErrorCode.EVENT_DESERIALIZE_FAILED,
          field + " 가 UUID 형식이 아닙니다: " + value);
    }
  }

  private static LocalDateTime time(Instant value, String field) {
    if (value == null) {
      throw new BusinessException(EventErrorCode.EVENT_DESERIALIZE_FAILED, field + " 가 없습니다.");
    }
    return LocalDateTime.ofInstant(value, ZoneId.systemDefault());
  }
}
