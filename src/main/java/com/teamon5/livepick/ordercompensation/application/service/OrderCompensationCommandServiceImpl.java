package com.teamon5.livepick.ordercompensation.application.service;

import com.teamon5.livepick.ordercompensation.domain.enums.CompensationAction;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationTarget;
import com.teamon5.livepick.ordercompensation.domain.model.OrderCompensation;
import com.teamon5.livepick.ordercompensation.domain.repository.OrderCompensationRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class OrderCompensationCommandServiceImpl implements OrderCompensationCommandService {

  private final OrderCompensationRepository orderCompensationRepository;

  @Override
  public void recordStockReleaseFailure(UUID orderUuid) {
    record(orderUuid, CompensationTarget.PRODUCT_STOCK);
  }

  @Override
  public void recordCouponReleaseFailure(UUID orderUuid) {
    record(orderUuid, CompensationTarget.COUPON);
  }

  // 재고·쿠폰 해제는 주문 단위 요청이라 재시도에 필요한 값은 orderUuid뿐이다.
  private void record(UUID orderUuid, CompensationTarget target) {
    orderCompensationRepository.save(OrderCompensation.create(orderUuid, target,
        CompensationAction.RELEASE, "{\"orderUuid\":\"" + orderUuid + "\"}",
        LocalDateTime.now()));
  }
}
