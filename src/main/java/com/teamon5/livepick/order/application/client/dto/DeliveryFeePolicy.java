package com.teamon5.livepick.order.application.client.dto;

// 배송비 원천(PR-5·SH-2)이 정해지기 전까지 실제 연동은 NONE을 쓴다.
// freeShippingThreshold가 null이면 무료배송 기준이 없다.
public record DeliveryFeePolicy(long baseFee, Long freeShippingThreshold) {

  public static final DeliveryFeePolicy NONE = new DeliveryFeePolicy(0L, null);
}
