package com.teamon5.livepick.order.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.dto.OrderReturnCommand;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.PickupMethod;
import com.teamon5.livepick.order.domain.enums.ReturnReason;
import com.teamon5.livepick.order.domain.enums.ReturnStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderReturn;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.order.infrastructure.repository.OrderReturnRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;

// 반품 신청이 주문 상태와 반품 행을 함께 저장하는지 실제 MySQL로 확인한다.
@Import({OrderReturnServiceImpl.class, OrderReturnRepositoryImpl.class,
    OrderDeliveryServiceImpl.class, OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderReturnServiceTest extends MySqlIntegrationTest {

  @Autowired
  private OrderReturnService returnService;

  @Autowired
  private OrderDeliveryService deliveryService;

  @Autowired
  private OrderCommandService commandService;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Test
  void 배송_완료된_주문의_반품을_신청하면_묶음이_반품_요청이_되고_신청이_저장된다() {
    Order order = deliveredOrder();

    OrderReturn saved = returnService.requestReturn(order.getAccountUuid(), order.getOrderUuid(),
        command(order, ReturnReason.CHANGE_OF_MIND));

    assertThat(saved.getStatus()).isEqualTo(ReturnStatus.REQUESTED);
    assertThat(saved.getReturnFee()).isEqualTo(OrderReturn.BUYER_FAULT_RETURN_FEE);
    Order found = orderRepository.findByOrderUuid(order.getOrderUuid()).orElseThrow();
    assertThat(found.getShops().get(0).getDeliveryStatus())
        .isEqualTo(DeliveryStatus.RETURN_REQUESTED);
    assertThat(returnService.getReturn(order.getAccountUuid(), order.getOrderUuid(),
        saved.getReturnUuid()).getReason()).isEqualTo(ReturnReason.CHANGE_OF_MIND);
  }

  @Test
  void 배송이_끝나지_않은_주문은_반품을_신청할_수_없고_신청도_남지_않는다() {
    Order order = paidOrder();

    assertErrorCode(() -> returnService.requestReturn(order.getAccountUuid(),
        order.getOrderUuid(), command(order, ReturnReason.DAMAGED)),
        OrderErrorCode.RETURN_NOT_AVAILABLE);
  }

  @Test
  void 남의_주문은_반품을_신청할_수_없다() {
    Order order = deliveredOrder();

    assertErrorCode(() -> returnService.requestReturn(UUID.randomUUID(), order.getOrderUuid(),
        command(order, ReturnReason.DAMAGED)), OrderErrorCode.ORDER_NOT_FOUND);
    assertErrorCode(() -> returnService.requestReturn(null, order.getOrderUuid(),
        command(order, ReturnReason.DAMAGED)), CommonErrorCode.UNAUTHORIZED);
  }

  @Test
  void 남의_반품이나_다른_주문의_반품은_조회할_수_없다() {
    Order order = deliveredOrder();
    OrderReturn saved = returnService.requestReturn(order.getAccountUuid(), order.getOrderUuid(),
        command(order, ReturnReason.DAMAGED));

    assertErrorCode(() -> returnService.getReturn(UUID.randomUUID(), order.getOrderUuid(),
        saved.getReturnUuid()), OrderErrorCode.RETURN_NOT_FOUND);
    assertErrorCode(() -> returnService.getReturn(order.getAccountUuid(), UUID.randomUUID(),
        saved.getReturnUuid()), OrderErrorCode.RETURN_NOT_FOUND);
    assertErrorCode(() -> returnService.getReturn(order.getAccountUuid(), order.getOrderUuid(),
        UUID.randomUUID()), OrderErrorCode.RETURN_NOT_FOUND);
  }

  @Test
  void 주문의_반품_신청을_최신순으로_주고_남의_주문은_404다() {
    Order order = deliveredOrder();
    assertThat(returnService.getReturns(order.getAccountUuid(), order.getOrderUuid())).isEmpty();
    OrderReturn first = returnService.requestReturn(order.getAccountUuid(), order.getOrderUuid(),
        command(order, ReturnReason.DAMAGED));
    OrderShop shop = order.getShops().get(0);
    returnService.rejectReturn(shop.getShopUuid(), shop.getOrderShopUuid(), "사용 흔적");
    OrderReturn second = returnService.requestReturn(order.getAccountUuid(),
        order.getOrderUuid(), command(order, ReturnReason.CHANGE_OF_MIND));

    assertThat(returnService.getReturns(order.getAccountUuid(), order.getOrderUuid()))
        .extracting(OrderReturn::getReturnUuid, OrderReturn::getStatus)
        .containsExactly(tuple(second.getReturnUuid(), ReturnStatus.REQUESTED),
            tuple(first.getReturnUuid(), ReturnStatus.REJECTED));
    assertErrorCode(() -> returnService.getReturns(UUID.randomUUID(), order.getOrderUuid()),
        OrderErrorCode.ORDER_NOT_FOUND);
    assertErrorCode(() -> returnService.getReturns(null, order.getOrderUuid()),
        CommonErrorCode.UNAUTHORIZED);
  }

  private Order paidOrder() {
    return OrderCancelFixture.markPaid(orderRepository, transactionManager,
        OrderCancelFixture.saveOrder(commandService, transactionManager, 1));
  }

  private Order deliveredOrder() {
    Order order = paidOrder();
    OrderShop shop = order.getShops().get(0);
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.IN_DELIVERY, "CJ", "1234");
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.DELIVERED, null, null);
    return order;
  }

  private static OrderReturnCommand command(Order order, ReturnReason reason) {
    return new OrderReturnCommand(order.getShops().get(0).getOrderShopUuid(), reason, "상세",
        PickupMethod.COURIER_PICKUP, null);
  }

  private static void assertErrorCode(ThrowingCallable callable, Object errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
