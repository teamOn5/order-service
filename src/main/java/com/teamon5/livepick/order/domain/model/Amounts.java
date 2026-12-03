package com.teamon5.livepick.order.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.util.List;
import java.util.function.ToLongFunction;

final class Amounts {

  private Amounts() {
  }

  static <T> long sum(List<T> values, ToLongFunction<T> amount) {
    long total = 0;
    for (T value : values) {
      total = add(total, amount.applyAsLong(value));
    }
    return total;
  }

  static long add(long left, long right) {
    try {
      return Math.addExact(left, right);
    } catch (ArithmeticException e) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDER_AMOUNT, e);
    }
  }
}
