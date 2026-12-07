package com.teamon5.livepick.payment.application.dto;

import java.util.List;
import java.util.UUID;

// OrderCancelRequested에서 결제 취소에 필요한 값만 형식을 확인해 옮긴 것이다.
public record PaymentCancelCommand(
    UUID orderUuid,
    UUID cancelRequestUuid,
    String cancelType,
    List<UUID> orderItemUuids,
    long refundAmount,
    String reason) {

  public PaymentCancelCommand {
    orderItemUuids = List.copyOf(orderItemUuids);
  }

  public List<String> orderItemUuidStrings() {
    return orderItemUuids.stream().map(UUID::toString).toList();
  }
}
