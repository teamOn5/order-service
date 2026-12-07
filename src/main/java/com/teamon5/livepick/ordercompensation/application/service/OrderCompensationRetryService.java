package com.teamon5.livepick.ordercompensation.application.service;

import java.time.LocalDateTime;

public interface OrderCompensationRetryService {

  // 다음 시도 시각이 지난 보상 건을 최대 batchSize건 다시 해제하고, 이 인스턴스가 처리한 건수를 돌려준다.
  int retryDue(LocalDateTime now, int batchSize);
}
