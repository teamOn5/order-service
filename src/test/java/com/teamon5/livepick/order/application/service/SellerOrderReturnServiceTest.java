package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.orderRow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.application.dto.OrderReturnCommand;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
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
import java.util.Map;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

// 판매자의 반품 승인·거절이 주문·반품·Outbox를 함께 바꾸는지 실제 MySQL로 확인한다.
@Import({OrderReturnServiceImpl.class, OrderReturnRepositoryImpl.class,
    OrderDeliveryServiceImpl.class, OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class SellerOrderReturnServiceTest extends MySqlIntegrationTest {

  private static final String CANCEL_REQUESTED = "OrderCancelRequested";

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

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 승인하면_주문은_취소_요청이_되고_반품_승인_사유로_환불을_요청한다() {
    Order order = returnRequestedOrder();
    OrderShop shop = order.getShops().get(0);

    OrderReturn approved = returnService.approveReturn(shop.getShopUuid(),
        shop.getOrderShopUuid());

    assertThat(approved.getStatus()).isEqualTo(ReturnStatus.APPROVED);
    assertThat(approved.getDecidedAt()).isNotNull();
    Map<String, Object> row = orderRow(jdbcTemplate, order);
    assertThat(row.get("status")).isEqualTo("CANCEL_REQUESTED");
    assertThat(row.get("status_before_cancel")).isEqualTo("PAID");
    assertThat(row.get("cancel_request_uuid")).isNotNull();
    assertThat(countEvents(jdbcTemplate, order, CANCEL_REQUESTED)).isOne();
    assertThat(jdbcTemplate.queryForObject("SELECT payload FROM order_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = ?", String.class,
        order.getOrderUuid().toString(), CANCEL_REQUESTED))
        .contains("SELLER_APPROVED_RETURN");
    Order found = orderRepository.findByOrderUuid(order.getOrderUuid()).orElseThrow();
    assertThat(found.getShops().get(0).getDeliveryStatus())
        .isEqualTo(DeliveryStatus.RETURN_REQUESTED);
  }

  @Test
  void 거절하면_배송_완료로_돌아가고_사유가_남는다() {
    Order order = returnRequestedOrder();
    OrderShop shop = order.getShops().get(0);

    OrderReturn rejected = returnService.rejectReturn(shop.getShopUuid(),
        shop.getOrderShopUuid(), "사용 흔적이 있음");

    assertThat(rejected.getStatus()).isEqualTo(ReturnStatus.REJECTED);
    assertThat(rejected.getRejectReason()).isEqualTo("사용 흔적이 있음");
    Order found = orderRepository.findByOrderUuid(order.getOrderUuid()).orElseThrow();
    assertThat(found.getShops().get(0).getDeliveryStatus()).isEqualTo(DeliveryStatus.DELIVERED);
    assertThat(found.getShops().get(0).getItems().get(0).getStatus())
        .isEqualTo(OrderItemStatus.PAID);
    assertThat(countEvents(jdbcTemplate, order, CANCEL_REQUESTED)).isZero();
  }

  @Test
  void 거절된_반품은_다시_승인할_수_없고_새로_신청할_수_있다() {
    Order order = returnRequestedOrder();
    OrderShop shop = order.getShops().get(0);
    returnService.rejectReturn(shop.getShopUuid(), shop.getOrderShopUuid(), "사용 흔적");

    assertErrorCode(() -> returnService.approveReturn(shop.getShopUuid(),
        shop.getOrderShopUuid()), OrderErrorCode.RETURN_NOT_FOUND);
    assertThat(returnService.requestReturn(order.getAccountUuid(), order.getOrderUuid(),
        command(order)).getStatus()).isEqualTo(ReturnStatus.REQUESTED);
  }

  @Test
  void 다른_쇼핑몰이나_반품_신청이_없는_주문은_처리할_수_없다() {
    Order order = returnRequestedOrder();
    OrderShop shop = order.getShops().get(0);
    Order delivered = deliveredOrder();
    OrderShop deliveredShop = delivered.getShops().get(0);

    assertErrorCode(() -> returnService.approveReturn(UUID.randomUUID(),
        shop.getOrderShopUuid()), OrderErrorCode.ORDER_NOT_FOUND);
    assertErrorCode(() -> returnService.rejectReturn(deliveredShop.getShopUuid(),
        deliveredShop.getOrderShopUuid(), "사유"), OrderErrorCode.RETURN_NOT_FOUND);
  }

  @Test
  void 승인된_반품은_다시_승인하거나_거절할_수_없다() {
    Order order = returnRequestedOrder();
    OrderShop shop = order.getShops().get(0);
    returnService.approveReturn(shop.getShopUuid(), shop.getOrderShopUuid());

    assertErrorCode(() -> returnService.approveReturn(shop.getShopUuid(),
        shop.getOrderShopUuid()), OrderErrorCode.INVALID_RETURN_STATUS_TRANSITION);
    assertErrorCode(() -> returnService.rejectReturn(shop.getShopUuid(),
        shop.getOrderShopUuid(), "사유"), OrderErrorCode.INVALID_RETURN_STATUS_TRANSITION);
    assertThat(countEvents(jdbcTemplate, order, CANCEL_REQUESTED)).isOne();
  }

  @Test
  void 판매자는_묶음의_가장_최근_반품을_보고_다른_쇼핑몰이나_신청이_없으면_404다() {
    Order order = returnRequestedOrder();
    OrderShop shop = order.getShops().get(0);
    returnService.approveReturn(shop.getShopUuid(), shop.getOrderShopUuid());

    OrderReturn found = returnService.getSellerReturn(shop.getShopUuid(),
        shop.getOrderShopUuid());

    assertThat(found.getStatus()).isEqualTo(ReturnStatus.APPROVED);
    assertThat(found.getReason()).isEqualTo(ReturnReason.DEFECT_SELLER);
    assertErrorCode(() -> returnService.getSellerReturn(UUID.randomUUID(),
        shop.getOrderShopUuid()), OrderErrorCode.RETURN_NOT_FOUND);
    OrderShop other = deliveredOrder().getShops().get(0);
    assertErrorCode(() -> returnService.getSellerReturn(other.getShopUuid(),
        other.getOrderShopUuid()), OrderErrorCode.RETURN_NOT_FOUND);
  }

  private Order deliveredOrder() {
    Order order = OrderCancelFixture.markPaid(orderRepository, transactionManager,
        OrderCancelFixture.saveOrder(commandService, transactionManager, 1));
    OrderShop shop = order.getShops().get(0);
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.IN_DELIVERY, "CJ", "1234");
    deliveryService.updateDelivery(shop.getShopUuid(), shop.getOrderShopUuid(),
        DeliveryStatus.DELIVERED, null, null);
    return order;
  }

  private Order returnRequestedOrder() {
    Order order = deliveredOrder();
    returnService.requestReturn(order.getAccountUuid(), order.getOrderUuid(), command(order));
    return order;
  }

  private static OrderReturnCommand command(Order order) {
    return new OrderReturnCommand(order.getShops().get(0).getOrderShopUuid(),
        ReturnReason.DEFECT_SELLER, null, PickupMethod.COURIER_PICKUP, null);
  }

  private static void assertErrorCode(ThrowingCallable callable, Object errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
