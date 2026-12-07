package com.teamon5.livepick.order.domain.model;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

// 쇼핑몰 쿠폰 할인액을 상품 주문 금액 비율로 나눈다. 부분 취소 시 상품별 할인 근거로 쓴다.
// 1원 미만은 버리고, 버려서 남은 금액은 버린 몫이 큰 상품부터 1원씩 더한다.
// 이렇게 하면 어느 상품도 자기 주문 금액보다 많이 할인받지 않는다.
public final class CouponDiscountAllocation {

  private CouponDiscountAllocation() {
  }

  public static List<Long> allocate(long discountAmount, List<Long> lineAmounts) {
    long total = lineAmounts.stream().mapToLong(Long::longValue).sum();
    if (discountAmount <= 0 || total <= 0) {
      return lineAmounts.stream().map(amount -> 0L).toList();
    }
    BigInteger discount = BigInteger.valueOf(discountAmount);
    BigInteger divisor = BigInteger.valueOf(total);
    List<Long> shares = new ArrayList<>();
    List<BigInteger> remainders = new ArrayList<>();
    for (long amount : lineAmounts) {
      BigInteger[] divided = discount.multiply(BigInteger.valueOf(amount))
          .divideAndRemainder(divisor);
      shares.add(divided[0].longValueExact());
      remainders.add(divided[1]);
    }
    long left = discountAmount - shares.stream().mapToLong(Long::longValue).sum();
    IntStream.range(0, lineAmounts.size()).boxed()
        .sorted(Comparator.comparing(remainders::get, Comparator.reverseOrder())
            .thenComparing(lineAmounts::get, Comparator.reverseOrder()))
        .limit(left)
        .forEach(index -> shares.set(index, shares.get(index) + 1));
    return List.copyOf(shares);
  }
}
