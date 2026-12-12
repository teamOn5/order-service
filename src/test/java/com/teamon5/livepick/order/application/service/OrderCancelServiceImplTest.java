package com.teamon5.livepick.order.application.service;

import static com.teamon5.livepick.order.application.service.OrderCancelFixture.FINAL_AMOUNT;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.countEvents;
import static com.teamon5.livepick.order.application.service.OrderCancelFixture.orderRow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.event.EventJson;
import com.msa.common.event.order.OrderCancelRequestedEvent;
import com.teamon5.livepick.order.application.dto.OrderCancelResult;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.service.OrderEventPublishServiceImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import com.teamon5.livepick.orderevent.infrastructure.messaging.InventoryRejectionConsumer;
import com.teamon5.livepick.orderevent.infrastructure.repository.ProcessedEventRepositoryImpl;
import com.teamon5.livepick.payment.application.service.OrderEventServiceImpl;
import com.teamon5.livepick.payment.application.service.PaymentCancelServiceImpl;
import com.teamon5.livepick.payment.application.service.PaymentEventPublishServiceImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentTransactionRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentOutboxEventRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentPendingCancelRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentProcessedEventRepositoryImpl;
import com.teamon5.livepick.payment.domain.repository.PaymentRepository;
import com.teamon5.livepick.payment.domain.repository.PaymentTransactionRepository;
import com.teamon5.livepick.payment.domain.model.Payment;
import com.teamon5.livepick.payment.domain.model.PaymentTransaction;
import com.teamon5.livepick.payment.application.client.PaymentGatewayClient;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayPayment;
import com.teamon5.livepick.payment.application.client.dto.PaymentGatewayResult;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

// 취소 요청이 주문 상태와 OrderCancelRequested를 한 트랜잭션에 남기는지 실제 MySQL로 확인한다.
@Import({OrderCancelServiceImpl.class, OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class,
    InventoryRejectionConsumer.class, ProcessedEventRepositoryImpl.class,
    OrderEventServiceImpl.class, PaymentCancelServiceImpl.class,
    PaymentEventPublishServiceImpl.class, PaymentRepositoryImpl.class,
    PaymentTransactionRepositoryImpl.class, PaymentOutboxEventRepositoryImpl.class,
    PaymentPendingCancelRepositoryImpl.class, PaymentProcessedEventRepositoryImpl.class})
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

  @Autowired private InventoryRejectionConsumer inventoryConsumer;
  @Autowired private OrderEventServiceImpl paymentEvents;
  @Autowired private PaymentRepository payments;
  @Autowired private PaymentTransactionRepository paymentTransactions;
  @MockitoBean private PaymentGatewayClient gateway;

  @org.springframework.boot.test.context.TestConfiguration
  static class JsonConfig {
    @org.springframework.context.annotation.Bean
    JsonMapper jsonMapper() {
      return JsonMapper.builder().build();
    }
  }

  @Test
  void inventoryRejectionRequestsAndRefundsApprovedPaymentOnce() {
    Order order = OrderCancelFixture.markPaid(orderRepository, transactionManager, saveOrder());
    var now = LocalDateTime.now();
    var payment = payments.save(Payment.create(order.getOrderUuid(), order.getAccountUuid(),
        "상품 주문", FINAL_AMOUNT, now.minusMinutes(1)));
    payment.startApproval("pk-" + UUID.randomUUID(), FINAL_AMOUNT, now);
    payment = payments.save(payment);
    var approval = PaymentTransaction.approve(payment.getId(), FINAL_AMOUNT, now);
    approval.succeed("approve-" + UUID.randomUUID(), now);
    paymentTransactions.save(approval);
    payment.approve("카드", "https://receipt", now);
    payments.save(payment);

    String rejection = """
        {"eventId":"%s","type":"InventoryConfirmationRejected","orderId":"%s"}
        """.formatted(UUID.randomUUID(), order.getOrderUuid());
    inventoryConsumer.consume(rejection);
    inventoryConsumer.consume(rejection);

    var event = cancelRequested(order);
    assertThat(event.refundAmount()).isEqualTo(FINAL_AMOUNT);
    assertThat(event.reason()).isEqualTo("INVENTORY_RESERVATION_RELEASED");
    assertThat(event.requestedBy()).isEqualTo("SYSTEM");
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isOne();
    var key = UUID.fromString(event.cancelRequestUuid());
    String reason = "재고 예약 해제로 주문 취소";
    org.mockito.Mockito.when(gateway.cancel(payment.getPaymentKey(), FINAL_AMOUNT, reason, key))
        .thenReturn(PaymentGatewayResult.success(new PaymentGatewayPayment(payment.getPaymentKey(),
            "refund-" + key, payment.getPaymentUuid().toString(), "CANCELED", "카드", FINAL_AMOUNT,
            0, now, "https://receipt", List.of())));

    String message = cancelRequestedMessage(order);
    paymentEvents.handle(message);
    paymentEvents.handle(message);

    org.mockito.Mockito.verify(gateway).cancel(payment.getPaymentKey(), FINAL_AMOUNT, reason, key);
    assertThat(jdbcTemplate.queryForMap(
        "SELECT status, canceled_amount FROM payments WHERE payment_uuid = ?",
        payment.getPaymentUuid().toString())).containsEntry("status", "CANCELED")
        .containsEntry("canceled_amount", FINAL_AMOUNT);
  }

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
    return EventJson.fromJson(cancelRequestedMessage(order), OrderCancelRequestedEvent.class)
        .payload();
  }

  private String cancelRequestedMessage(Order order) {
    return jdbcTemplate.queryForObject("SELECT payload FROM order_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = 'OrderCancelRequested'", String.class,
        order.getOrderUuid().toString());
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
