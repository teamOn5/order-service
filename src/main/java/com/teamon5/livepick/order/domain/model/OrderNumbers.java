package com.teamon5.livepick.order.domain.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

// 고객·CS에 보여 주는 주문번호다. 유일성은 DB 유니크 제약이 보장하고, 충돌하면 새로 만든다.
public final class OrderNumbers {

  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
  private static final int RANDOM_BOUND = 1_000_000;

  private OrderNumbers() {
  }

  public static String next(LocalDateTime now) {
    return "ORD" + now.format(TIME)
        + String.format("%06d", ThreadLocalRandom.current().nextInt(RANDOM_BOUND));
  }
}
