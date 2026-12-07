package com.teamon5.livepick.order.domain.model;

import java.time.LocalDateTime;

// 판매자가 등록한 택배사·송장번호와 발송·배송 완료 시각이다. 발송 전에는 모두 비어 있다.
public record Shipment(String courierCompany, String trackingNumber, LocalDateTime shippedAt,
                       LocalDateTime deliveredAt) {

  public static final Shipment NONE = new Shipment(null, null, null, null);

  boolean hasSameTracking(String courierCompany, String trackingNumber) {
    return courierCompany.equals(this.courierCompany)
        && trackingNumber.equals(this.trackingNumber);
  }
}
