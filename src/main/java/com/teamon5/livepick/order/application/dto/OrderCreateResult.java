package com.teamon5.livepick.order.application.dto;

import com.teamon5.livepick.order.domain.model.Order;

// created가 false면 같은 멱등키로 이미 만든 주문을 돌려준 것이다.
public record OrderCreateResult(Order order, boolean created) {
}
