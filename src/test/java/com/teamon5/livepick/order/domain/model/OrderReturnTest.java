package com.teamon5.livepick.order.domain.model;

import static com.teamon5.livepick.order.domain.model.OrderFixtures.NOW;
import static com.teamon5.livepick.order.domain.model.OrderFixtures.directOrder;
import static com.teamon5.livepick.order.domain.model.OrderFixtures.item;
import static com.teamon5.livepick.order.domain.model.OrderFixtures.shop;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.PickupMethod;
import com.teamon5.livepick.order.domain.enums.ReturnReason;
import com.teamon5.livepick.order.domain.enums.ReturnStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.time.LocalDateTime;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OrderReturnTest {

  private static final LocalDateTime LATER = NOW.plusHours(1);

  private final Order order = directOrder(shop(3_000L, item(10_000L, 1, 0L)));
  private final OrderShop shop = order.getShops().get(0);

  @ParameterizedTest
  @CsvSource({"CHANGE_OF_MIND, 6000", "SIZE_COLOR, 6000", "DEFECT_SELLER, 0",
      "WRONG_DELIVERY, 0", "DAMAGED, 0"})
  void 구매자_귀책_반품만_반품_배송비를_기록한다(ReturnReason reason, long returnFee) {
    OrderReturn orderReturn = create(reason);

    assertThat(orderReturn.getReturnFee()).isEqualTo(returnFee);
    assertThat(orderReturn.isBuyerFault()).isEqualTo(returnFee > 0);
  }

  @Test
  void 신청하면_주문과_쇼핑몰_묶음과_신청자를_기록한다() {
    OrderReturn orderReturn = OrderReturn.create(order, shop, ReturnReason.DAMAGED, "  파손  ",
        PickupMethod.SELF_SEND, " ", NOW);

    assertThat(orderReturn.getStatus()).isEqualTo(ReturnStatus.REQUESTED);
    assertThat(orderReturn.getOrderUuid()).isEqualTo(order.getOrderUuid());
    assertThat(orderReturn.getOrderShopUuid()).isEqualTo(shop.getOrderShopUuid());
    assertThat(orderReturn.getShopUuid()).isEqualTo(shop.getShopUuid());
    assertThat(orderReturn.getAccountUuid()).isEqualTo(order.getAccountUuid());
    assertThat(orderReturn.getReasonDetail()).isEqualTo("파손");
    assertThat(orderReturn.getDriverMessage()).isNull();
    assertThat(orderReturn.getRequestedAt()).isEqualTo(NOW);
  }

  @Test
  void 사유와_회수_방법이_없거나_길이를_넘으면_거절한다() {
    assertErrorCode(() -> OrderReturn.create(order, shop, null, null, PickupMethod.SELF_SEND,
        null, NOW), OrderErrorCode.INVALID_RETURN_REQUEST);
    assertErrorCode(() -> OrderReturn.create(order, shop, ReturnReason.DAMAGED, null, null,
        null, NOW), OrderErrorCode.INVALID_RETURN_REQUEST);
    assertErrorCode(() -> OrderReturn.create(order, shop, ReturnReason.DAMAGED, "가".repeat(501),
        PickupMethod.SELF_SEND, null, NOW), OrderErrorCode.INVALID_RETURN_REQUEST);
    assertErrorCode(() -> OrderReturn.create(order, shop, ReturnReason.DAMAGED, null,
        PickupMethod.SELF_SEND, "가".repeat(101), NOW), OrderErrorCode.INVALID_RETURN_REQUEST);
  }

  @Test
  void 승인한_뒤_환불이_끝나면_완료된다() {
    OrderReturn orderReturn = create(ReturnReason.DAMAGED);

    orderReturn.approve(NOW);
    orderReturn.complete(LATER);

    assertThat(orderReturn.getStatus()).isEqualTo(ReturnStatus.COMPLETED);
    assertThat(orderReturn.getDecidedAt()).isEqualTo(NOW);
    assertThat(orderReturn.getCompletedAt()).isEqualTo(LATER);
  }

  @Test
  void 환불이_실패하면_신청_상태로_돌아가_다시_승인할_수_있다() {
    OrderReturn orderReturn = create(ReturnReason.DAMAGED);
    orderReturn.approve(NOW);

    orderReturn.revertApproval();

    assertThat(orderReturn.getStatus()).isEqualTo(ReturnStatus.REQUESTED);
    assertThat(orderReturn.getDecidedAt()).isNull();
    orderReturn.approve(LATER);
    assertThat(orderReturn.getStatus()).isEqualTo(ReturnStatus.APPROVED);
  }

  @Test
  void 거절하면_사유를_남기고_더_처리할_수_없다() {
    OrderReturn orderReturn = create(ReturnReason.CHANGE_OF_MIND);

    orderReturn.reject("사용 흔적이 있습니다.", NOW);

    assertThat(orderReturn.getStatus()).isEqualTo(ReturnStatus.REJECTED);
    assertThat(orderReturn.getRejectReason()).isEqualTo("사용 흔적이 있습니다.");
    assertErrorCode(() -> orderReturn.approve(LATER),
        OrderErrorCode.INVALID_RETURN_STATUS_TRANSITION);
  }

  @Test
  void 거절_사유가_없거나_길면_거절할_수_없다() {
    OrderReturn orderReturn = create(ReturnReason.CHANGE_OF_MIND);

    assertErrorCode(() -> orderReturn.reject(" ", NOW), OrderErrorCode.INVALID_RETURN_REQUEST);
    assertErrorCode(() -> orderReturn.reject("가".repeat(256), NOW),
        OrderErrorCode.INVALID_RETURN_REQUEST);
  }

  @Test
  void 신청_상태가_아니면_완료하거나_되돌릴_수_없다() {
    OrderReturn orderReturn = create(ReturnReason.DAMAGED);

    assertErrorCode(() -> orderReturn.complete(NOW),
        OrderErrorCode.INVALID_RETURN_STATUS_TRANSITION);
    assertErrorCode(orderReturn::revertApproval, OrderErrorCode.INVALID_RETURN_STATUS_TRANSITION);
  }

  private OrderReturn create(ReturnReason reason) {
    return OrderReturn.create(order, shop, reason, "상세", PickupMethod.COURIER_PICKUP,
        "문 앞", NOW);
  }

  private void assertErrorCode(ThrowingCallable callable, OrderErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
