package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.FINAL_AMOUNT;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.orderRow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.event.EventJson;
import com.teamon5.livepick.order.application.dto.OrderCancelResult;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.dto.OrderCancelRequestedEvent;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

// 취소 요청이 주문 상태와 OrderCancelRequested를 한 트랜잭션에 남기는지 실제 MySQL로 확인한다.
@Import({OrderCancelServiceImpl.class, OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class OrderCancelServiceImplTest extends MySqlIntegrationTest {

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
  void 결제_전_주문을_취소_요청하면_환불_요청_금액_0으로_OrderCancelRequested를_남긴다() {
    Order order = saveOrder();

    OrderCancelResult result = cancelService.requestCancel(order.getAccountUuid(),
        order.getOrderUuid(), "  단순 변심  ");

    assertThat(result.order().getStatus()).isEqualTo(OrderStatus.CANCEL_REQUESTED);
    assertThat(result.refundAmount()).isZero();
    assertThat(orderRow(jdbcTemplate, order))
        .containsEntry("status", "CANCEL_REQUESTED")
        .containsEntry("status_before_cancel", "CREATED")
        .containsEntry("cancel_request_uuid", result.order().getCancelRequestUuid().toString());
    OrderCancelRequestedEvent event = cancelRequested(order);
    assertThat(event.cancelRequestUuid())
        .isEqualTo(result.order().getCancelRequestUuid().toString());
    assertThat(event.cancelType()).isEqualTo("FULL");
    assertThat(event.orderItemUuids()).containsExactly(
        order.getShops().get(0).getItems().get(0).getOrderItemUuid().toString());
    assertThat(event.refundAmount()).isZero();
    assertThat(event.requestedBy()).isEqualTo("BUYER");
    assertThat(event.reason()).isEqualTo("BUYER_REQUEST");
    assertThat(event.reasonDetail()).isEqualTo("단순 변심");
  }

  @Test
  void 결제된_주문을_취소_요청하면_남은_결제액_전부를_환불_요청한다() {
    Order order = OrderCancelFixture.markPaid(orderRepository, transactionManager, saveOrder());

    OrderCancelResult result = cancelService.requestCancel(order.getAccountUuid(),
        order.getOrderUuid(), null);

    assertThat(result.refundAmount()).isEqualTo(FINAL_AMOUNT);
    assertThat(orderRow(jdbcTemplate, order)).containsEntry("status_before_cancel", "PAID");
    OrderCancelRequestedEvent event = cancelRequested(order);
    assertThat(event.refundAmount()).isEqualTo(FINAL_AMOUNT);
    assertThat(event.reasonDetail()).isNull();
  }

  @Test
  void 남의_주문이면_404로_거절하고_아무것도_남기지_않는다() {
    Order order = saveOrder();

    assertErrorCode(() -> cancelService.requestCancel(UUID.randomUUID(), order.getOrderUuid(),
        null), OrderErrorCode.ORDER_NOT_FOUND);

    assertThat(orderRow(jdbcTemplate, order)).containsEntry("status", "CREATED");
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isZero();
  }

  @Test
  void 계정이_없으면_401로_거절한다() {
    assertErrorCode(() -> cancelService.requestCancel(null, UUID.randomUUID(), null),
        CommonErrorCode.UNAUTHORIZED);
  }

  @Test
  void 이미_취소_요청_중이면_409로_거절한다() {
    Order order = saveOrder();
    cancelService.requestCancel(order.getAccountUuid(), order.getOrderUuid(), null);

    assertErrorCode(() -> cancelService.requestCancel(order.getAccountUuid(),
        order.getOrderUuid(), null), OrderErrorCode.CANCEL_ALREADY_REQUESTED);
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isOne();
  }

  private Order saveOrder() {
    return OrderCancelFixture.saveOrder(commandService, transactionManager);
  }

  private OrderCancelRequestedEvent cancelRequested(Order order) {
    String payload = jdbcTemplate.queryForObject("SELECT payload FROM order_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = 'OrderCancelRequested'", String.class,
        order.getOrderUuid().toString());
    return EventJson.fromJson(payload, OrderCancelRequestedEvent.class).payload();
  }

  private static void assertErrorCode(
      org.assertj.core.api.ThrowableAssert.ThrowingCallable callable,
      com.msa.common.core.error.ErrorCode errorCode) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(errorCode);
  }
}
