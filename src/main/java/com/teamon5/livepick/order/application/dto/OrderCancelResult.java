package com.teamon5.livepick.order.application.dto;

import com.teamon5.livepick.order.domain.model.Order;

// refundAmount는 OrderCancelRequested로 payment에 요청한 환불 금액이다.
public record OrderCancelResult(Order order, long refundAmount) {

}
