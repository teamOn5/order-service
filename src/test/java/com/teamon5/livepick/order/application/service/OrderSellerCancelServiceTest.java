package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.FINAL_AMOUNT;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.orderRow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.ErrorCode;
import com.msa.common.event.EventJson;
import com.teamon5.livepick.order.application.dto.OrderCancelResult;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.dto.OrderCancelRequestedEvent;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

// 판매자 취소 요청이 쇼핑몰 주문 기준으로 주문을 찾고 OrderCancelRequested(SELLER)를 남기는지 확인한다.
@Import({OrderCancelServiceImpl.class, OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderSellerCancelServiceTest extends MySqlIntegrationTest {

  @Autowired
  private OrderCancelService cancelService;

  @Autowired
  private OrderCommandService commandService;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 결제된_쇼핑몰_주문을_취소_요청하면_판매자_사유로_남은_결제액을_환불_요청한다() {
    Order order = savePaidOrder(1);
    OrderShop shop = order.getShops().get(0);

    OrderCancelResult result = cancelService.requestSellerCancel(shop.getShopUuid(),
        shop.getOrderShopUuid(), "  재고 소진  ");

    assertThat(result.order().getStatus()).isEqualTo(OrderStatus.CANCEL_REQUESTED);
    assertThat(result.refundAmount()).isEqualTo(FINAL_AMOUNT);
    assertThat(orderRow(jdbcTemplate, order))
        .containsEntry("status", "CANCEL_REQUESTED")
        .containsEntry("status_before_cancel", "PAID")
        .containsEntry("cancel_request_uuid", result.order().getCancelRequestUuid().toString());
    OrderCancelRequestedEvent event = cancelRequested(order);
    assertThat(event.cancelRequestUuid())
        .isEqualTo(result.order().getCancelRequestUuid().toString());
    assertThat(event.accountUuid()).isEqualTo(order.getAccountUuid().toString());
    assertThat(event.cancelType()).isEqualTo("FULL");
    assertThat(event.orderItemUuids()).containsExactly(
        shop.getItems().get(0).getOrderItemUuid().toString());
    assertThat(event.refundAmount()).isEqualTo(FINAL_AMOUNT);
    assertThat(event.requestedBy()).isEqualTo("SELLER");
    assertThat(event.reason()).isEqualTo("SELLER_REQUEST");
    assertThat(event.reasonDetail()).isEqualTo("재고 소진");
  }

  @Test
  void 다른_쇼핑몰의_주문이면_404로_거절하고_아무것도_남기지_않는다() {
    Order order = savePaidOrder(1);

    assertErrorCode(() -> cancelService.requestSellerCancel(UUID.randomUUID(),
            order.getShops().get(0).getOrderShopUuid(), "사유"),
        OrderErrorCode.ORDER_NOT_FOUND);

    assertThat(orderRow(jdbcTemplate, order)).containsEntry("status", "PAID");
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isZero();
  }

  @Test
  void 결제_전_주문은_판매자에게_없는_주문이다() {
    Order order = OrderCancelFixture.saveOrder(commandService, transactionManager);
    OrderShop shop = order.getShops().get(0);

    assertErrorCode(() -> cancelService.requestSellerCancel(shop.getShopUuid(),
        shop.getOrderShopUuid(), "사유"), OrderErrorCode.ORDER_NOT_FOUND);

    assertThat(orderRow(jdbcTemplate, order)).containsEntry("status", "CREATED");
  }

  @Test
  void 여러_쇼핑몰이_섞인_주문은_409로_거절하고_아무것도_남기지_않는다() {
    Order order = savePaidOrder(2);
    OrderShop shop = order.getShops().get(1);

    assertErrorCode(() -> cancelService.requestSellerCancel(shop.getShopUuid(),
        shop.getOrderShopUuid(), "사유"), OrderErrorCode.MULTI_SHOP_ORDER_CANCEL_NOT_SUPPORTED);

    assertThat(orderRow(jdbcTemplate, order)).containsEntry("status", "PAID");
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isZero();
  }

  @Test
  void 구매자가_이미_취소_요청했으면_409로_거절한다() {
    Order order = savePaidOrder(1);
    OrderShop shop = order.getShops().get(0);
    cancelService.requestCancel(order.getAccountUuid(), order.getOrderUuid(), null);

    assertErrorCode(() -> cancelService.requestSellerCancel(shop.getShopUuid(),
        shop.getOrderShopUuid(), "사유"), OrderErrorCode.CANCEL_ALREADY_REQUESTED);
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isOne();
  }

  @ParameterizedTest
  @ValueSource(strings = {"IN_DELIVERY", "DELIVERED"})
  void 배송이_시작됐으면_409로_거절한다(String deliveryStatus) {
    Order order = savePaidOrder(1);
    OrderShop shop = order.getShops().get(0);
    jdbcTemplate.update("UPDATE order_shops SET delivery_status = ? WHERE order_shop_uuid = ?",
        deliveryStatus, shop.getOrderShopUuid().toString());

    assertErrorCode(() -> cancelService.requestSellerCancel(shop.getShopUuid(),
        shop.getOrderShopUuid(), "사유"), OrderErrorCode.DELIVERY_ALREADY_STARTED);
    assertThat(orderRow(jdbcTemplate, order)).containsEntry("status", "PAID");
  }

  private Order savePaidOrder(int shopCount) {
    return OrderCancelFixture.markPaid(orderRepository, transactionManager,
        OrderCancelFixture.saveOrder(commandService, transactionManager, shopCount));
  }

  private OrderCancelRequestedEvent cancelRequested(Order order) {
    String payload = jdbcTemplate.queryForObject("SELECT payload FROM order_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = 'OrderCancelRequested'", String.class,
        order.getOrderUuid().toString());
    return EventJson.fromJson(payload, OrderCancelRequestedEvent.class).payload();
  }

  private static void assertErrorCode(ThrowingCallable callable, ErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
