package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.application.dto.AppliedCoupon;
import com.teamon5.livepick.order.application.dto.OrderDetail;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.Receiver;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record OrderDetailResponse(
    UUID orderId,
    String orderNumber,
    OrderStatus status,
    OrderSource orderSource,
    long totalRegularAmount,
    long totalProductAmount,
    long totalDiscountAmount,
    long totalDeliveryFee,
    long finalPaymentAmount,
    long totalRefundedAmount,
    String ordererName,
    ReceiverResponse receiver,
    LocalDateTime orderedAt,
    LocalDateTime paidAt,
    LocalDateTime canceledAt,
    LocalDateTime completedAt,
    List<OrderShopResponse> shops,
    List<CouponResponse> coupons) {

  public static OrderDetailResponse from(OrderDetail detail) {
    Order order = detail.order();
    return new OrderDetailResponse(order.getOrderUuid(), order.getOrderNumber(),
        order.getStatus(), order.getOrderSource(), order.getTotalRegularAmount(),
        order.getTotalProductAmount(), order.getTotalDiscountAmount(),
        order.getTotalDeliveryFee(), order.getFinalPaymentAmount(),
        order.getTotalRefundedAmount(), order.getOrdererName(),
        ReceiverResponse.from(order.getReceiver()), order.getOrderedAt(), order.getPaidAt(),
        order.getCanceledAt(), order.getCompletedAt(),
        order.getShops().stream().map(OrderShopResponse::from).toList(),
        detail.coupons().stream().map(CouponResponse::from).toList());
  }

  public record ReceiverResponse(String name, String phone, String zipCode, String address,
      String addressDetail) {

    static ReceiverResponse from(Receiver receiver) {
      return new ReceiverResponse(receiver.name(), receiver.phone(), receiver.zipCode(),
          receiver.address(), receiver.addressDetail());
    }
  }

  // orderShopId가 null이면 주문 전체에 적용한 쿠폰이다.
  public record CouponResponse(UUID orderShopId, String couponName, String issuerType,
      String discountType, Long fixedDiscountAmount, BigDecimal discountRate,
      Long maxDiscountAmount, long minimumOrderAmount, long discountAmount) {

    static CouponResponse from(AppliedCoupon coupon) {
      return new CouponResponse(coupon.orderShopUuid(), coupon.couponName(),
          coupon.issuerType(), coupon.discountType(), coupon.fixedDiscountAmount(),
          coupon.discountRate(), coupon.maxDiscountAmount(), coupon.minimumOrderAmount(),
          coupon.discountAmount());
    }
  }
}
