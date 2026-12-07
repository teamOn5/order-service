package com.teamon5.livepick.order.application.client.dto;

// 배송비 원천(PR-5·SH-2)이 정해지기 전까지 실제 연동은 NONE을 쓴다.
// freeShippingThreshold가 null이면 무료배송 기준이 없다.
public record DeliveryFeePolicy(long baseFee, Long freeShippingThreshold) {

  public static final DeliveryFeePolicy NONE = new DeliveryFeePolicy(0L, null);

  // 무료배송 기준은 쿠폰 적용 전 쇼핑몰 상품 금액과 비교한다.
  public long feeFor(long productAmount) {
    if (freeShippingThreshold != null && productAmount >= freeShippingThreshold) {
      return 0L;
    }
    return baseFee;
  }

  // 주문 당시 배송비 계산 근거로 order_shops.delivery_policy_snapshot(JSON)에 남긴다.
  public String toSnapshot() {
    return "{\"baseFee\":" + baseFee + ",\"freeShippingThreshold\":" + freeShippingThreshold
        + "}";
  }
}
