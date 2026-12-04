package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.order.domain.model.SellerOrder;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record SellerOrderDetailResponse(
    UUID orderShopId,
    UUID orderId,
    String orderNumber,
    OrderStatus orderStatus,
    DeliveryStatus deliveryStatus,
    LocalDateTime orderedAt,
    LocalDateTime paidAt,
    long regularAmount,
    long productAmount,
    long discountAmount,
    long deliveryFee,
    long paymentAmount,
    DeliveryResponse delivery,
    List<OrderItemResponse> items) {

  public static SellerOrderDetailResponse from(SellerOrder order) {
    OrderShop shop = order.shop();
    return new SellerOrderDetailResponse(shop.getOrderShopUuid(), order.orderUuid(),
        order.orderNumber(), order.orderStatus(), shop.getDeliveryStatus(), order.orderedAt(),
        order.paidAt(), shop.getRegularAmount(), shop.getProductAmount(),
        shop.getDiscountAmount(), shop.getDeliveryFee(), shop.getPaymentAmount(),
        DeliveryResponse.of(order.receiver(), shop.getDeliveryRequest()),
        shop.getItems().stream().map(OrderItemResponse::from).toList());
  }

  // 배송 처리에 필요한 수령인 정보만 담는다. 배송지 별칭·주문자 계정은 넣지 않는다.
  public record DeliveryResponse(String receiverName, String receiverPhone, String zipCode,
      String address, String addressDetail, String deliveryRequest) {

    static DeliveryResponse of(Receiver receiver, String deliveryRequest) {
      return new DeliveryResponse(receiver.name(), receiver.phone(), receiver.zipCode(),
          receiver.address(), receiver.addressDetail(), deliveryRequest);
    }
  }
}
