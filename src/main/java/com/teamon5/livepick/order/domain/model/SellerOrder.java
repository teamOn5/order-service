package com.teamon5.livepick.order.domain.model;

import com.teamon5.livepick.order.domain.enums.OrderStatus;
import java.time.LocalDateTime;
import java.util.UUID;

// 판매자에게 보여줄 쇼핑몰 주문 한 건과 그 주문의 공통 정보. 다른 쇼핑몰의 주문 내용은 담지 않는다.
public record SellerOrder(UUID orderUuid, String orderNumber, OrderStatus orderStatus,
    Receiver receiver, LocalDateTime orderedAt, LocalDateTime paidAt, OrderShop shop) {
}
