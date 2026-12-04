package com.teamon5.livepick.ordercompensation.application.service;

import java.util.UUID;

// 주문 생성 중 예약 해제(release)가 실패하면 재시도 대상으로 기록한다. 재시도는 스케줄러가 한다.
public interface OrderCompensationCommandService {

  void recordStockReleaseFailure(UUID orderUuid);

  void recordCouponReleaseFailure(UUID orderUuid);
}
