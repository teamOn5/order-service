package com.teamon5.livepick.ordercompensation.domain.repository;

import com.teamon5.livepick.ordercompensation.domain.model.OrderCompensation;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderCompensationRepository {

  OrderCompensation save(OrderCompensation compensation);

  Optional<OrderCompensation> findByCompensationUuid(UUID compensationUuid);

  // 다음 시도 시각이 지난 PENDING 건을 시도 시각이 이른 순으로 최대 limit건 가져온다.
  List<OrderCompensation> findDue(LocalDateTime now, int limit);

  // 아직 아무도 잡지 않은 건이면 다음 시도 시각을 leaseUntil로 미뤄 이 인스턴스가 선점한다.
  // 다른 인스턴스가 먼저 잡았거나 이미 끝난 건이면 false다.
  boolean claim(UUID compensationUuid, LocalDateTime now, LocalDateTime leaseUntil);
}
