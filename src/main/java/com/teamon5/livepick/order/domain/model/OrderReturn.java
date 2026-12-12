package com.teamon5.livepick.order.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.PickupMethod;
import com.teamon5.livepick.order.domain.enums.ReturnReason;
import com.teamon5.livepick.order.domain.enums.ReturnStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

// 쇼핑몰 묶음 하나의 반품 신청이다. 주문 상태는 Order가 바꾸고, 이 객체는 신청 내용과 처리 이력을 가진다.
@Getter
public class OrderReturn {

  // 구매자 귀책 반품의 왕복 배송비(프론트 반품 화면 기준)다. 부분 환불을 지원하기 전까지는 기록만 하고 환불액에서 빼지 않는다.
  public static final long BUYER_FAULT_RETURN_FEE = 6_000L;

  private static final int MAX_REASON_DETAIL_LENGTH = 500;
  private static final int MAX_DRIVER_MESSAGE_LENGTH = 100;
  private static final int MAX_REJECT_REASON_LENGTH = 255;

  private Long id;
  private final UUID returnUuid;
  private final UUID orderUuid;
  private final UUID orderShopUuid;
  private final UUID shopUuid;
  private final UUID accountUuid;
  private final ReturnReason reason;
  private final String reasonDetail;
  private final PickupMethod pickupMethod;
  private final String driverMessage;
  private final long returnFee;
  private final LocalDateTime requestedAt;
  private ReturnStatus status;
  private String rejectReason;
  private LocalDateTime decidedAt;
  private LocalDateTime completedAt;

  private OrderReturn(UUID returnUuid, UUID orderUuid, UUID orderShopUuid, UUID shopUuid,
      UUID accountUuid, ReturnReason reason, String reasonDetail, PickupMethod pickupMethod,
      String driverMessage, long returnFee, LocalDateTime requestedAt) {
    if (reason == null || pickupMethod == null
        || exceeds(reasonDetail, MAX_REASON_DETAIL_LENGTH)
        || exceeds(driverMessage, MAX_DRIVER_MESSAGE_LENGTH)) {
      throw new BusinessException(OrderErrorCode.INVALID_RETURN_REQUEST);
    }
    this.returnUuid = Objects.requireNonNull(returnUuid);
    this.orderUuid = Objects.requireNonNull(orderUuid);
    this.orderShopUuid = Objects.requireNonNull(orderShopUuid);
    this.shopUuid = Objects.requireNonNull(shopUuid);
    this.accountUuid = Objects.requireNonNull(accountUuid);
    this.reason = reason;
    this.reasonDetail = reasonDetail;
    this.pickupMethod = pickupMethod;
    this.driverMessage = driverMessage;
    this.returnFee = returnFee;
    this.requestedAt = Objects.requireNonNull(requestedAt);
  }

  public static OrderReturn create(Order order, OrderShop shop, ReturnReason reason,
      String reasonDetail, PickupMethod pickupMethod, String driverMessage, LocalDateTime now) {
    long returnFee = reason != null && reason.isBuyerFault() ? BUYER_FAULT_RETURN_FEE : 0L;
    OrderReturn orderReturn = new OrderReturn(UUID.randomUUID(), order.getOrderUuid(),
        shop.getOrderShopUuid(), shop.getShopUuid(), order.getAccountUuid(), reason,
        blankToNull(reasonDetail), pickupMethod, blankToNull(driverMessage), returnFee, now);
    orderReturn.status = ReturnStatus.REQUESTED;
    return orderReturn;
  }

  public static OrderReturn restore(Long id, UUID returnUuid, UUID orderUuid, UUID orderShopUuid,
      UUID shopUuid, UUID accountUuid, ReturnReason reason, String reasonDetail,
      PickupMethod pickupMethod, String driverMessage, long returnFee, ReturnStatus status,
      String rejectReason, LocalDateTime requestedAt, LocalDateTime decidedAt,
      LocalDateTime completedAt) {
    OrderReturn orderReturn = new OrderReturn(returnUuid, orderUuid, orderShopUuid, shopUuid,
        accountUuid, reason, reasonDetail, pickupMethod, driverMessage, returnFee, requestedAt);
    orderReturn.id = id;
    orderReturn.status = Objects.requireNonNull(status);
    orderReturn.rejectReason = rejectReason;
    orderReturn.decidedAt = decidedAt;
    orderReturn.completedAt = completedAt;
    return orderReturn;
  }

  public void approve(LocalDateTime now) {
    requireStatus(ReturnStatus.REQUESTED);
    this.status = ReturnStatus.APPROVED;
    this.decidedAt = Objects.requireNonNull(now);
  }

  public void reject(String rejectReason, LocalDateTime now) {
    if (rejectReason == null || rejectReason.isBlank()
        || rejectReason.length() > MAX_REJECT_REASON_LENGTH) {
      throw new BusinessException(OrderErrorCode.INVALID_RETURN_REQUEST);
    }
    requireStatus(ReturnStatus.REQUESTED);
    this.status = ReturnStatus.REJECTED;
    this.rejectReason = rejectReason;
    this.decidedAt = Objects.requireNonNull(now);
  }

  public void complete(LocalDateTime now) {
    requireStatus(ReturnStatus.APPROVED);
    this.status = ReturnStatus.COMPLETED;
    this.completedAt = Objects.requireNonNull(now);
  }

  // 환불이 실패하면 판매자가 다시 승인할 수 있게 신청 상태로 되돌린다.
  public void revertApproval() {
    requireStatus(ReturnStatus.APPROVED);
    this.status = ReturnStatus.REQUESTED;
    this.decidedAt = null;
  }

  public boolean isBuyerFault() {
    return reason.isBuyerFault();
  }

  private void requireStatus(ReturnStatus expected) {
    if (status != expected) {
      throw new BusinessException(OrderErrorCode.INVALID_RETURN_STATUS_TRANSITION);
    }
  }

  private static boolean exceeds(String value, int maxLength) {
    return value != null && value.length() > maxLength;
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
