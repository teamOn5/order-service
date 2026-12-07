package com.teamon5.livepick.payment.domain.model;

import java.time.Duration;

final class OutboxRetryBackoff {

  static final int MAX_ATTEMPTS = 10;
  private static final Duration INITIAL_DELAY = Duration.ofSeconds(10);
  private static final Duration MAX_DELAY = Duration.ofMinutes(10);

  private OutboxRetryBackoff() {
  }

  // 브로커 장애가 길어질수록 간격을 2배씩 늘려 부하를 줄인다.
  static Duration delayAfter(int failedAttempts) {
    Duration delay = INITIAL_DELAY;
    for (int i = 1; i < failedAttempts && delay.compareTo(MAX_DELAY) < 0; i++) {
      delay = delay.multipliedBy(2);
    }
    return delay.compareTo(MAX_DELAY) < 0 ? delay : MAX_DELAY;
  }
}
