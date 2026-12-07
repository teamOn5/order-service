package com.teamon5.livepick.payment.domain.repository;

import com.teamon5.livepick.payment.domain.model.PaymentOutboxEvent;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentOutboxEventRepository {

  PaymentOutboxEvent save(PaymentOutboxEvent event);

  Optional<PaymentOutboxEvent> findByEventId(UUID eventId);

  // 다음 시도 시각이 지난 PENDING 건을 저장 순서대로 limit건 돌려준다.
  // 같은 결제에 먼저 저장된 PENDING 건이 남아 있으면 뒤 건은 빼서 결제 단위 발행 순서를 지킨다.
  List<PaymentOutboxEvent> findDue(LocalDateTime now, int limit);

  // 아직 아무도 잡지 않은 건이면 다음 시도 시각을 leaseUntil로 미뤄 이 인스턴스가 선점한다.
  // 다른 인스턴스가 먼저 잡았거나 이미 끝난 건이면 false다.
  boolean claim(UUID eventId, LocalDateTime now, LocalDateTime leaseUntil);
}
