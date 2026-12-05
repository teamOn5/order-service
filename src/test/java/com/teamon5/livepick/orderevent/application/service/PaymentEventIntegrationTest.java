package com.teamon5.livepick.orderevent.application.service;

import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.FINAL_AMOUNT;
import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.approved;
import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.countEvents;
import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.failed;
import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.msa.common.event.EventJson;
import com.teamon5.livepick.order.application.service.OrderCommandService;
import com.teamon5.livepick.order.application.service.OrderCommandServiceImpl;
import com.teamon5.livepick.order.application.service.OrderPaymentServiceImpl;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponQueryServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.application.dto.OrderPaidEvent;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.ProcessedEventRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

// 처리 기록, 주문 상태, 결과 이벤트가 한 트랜잭션으로 묶이는지 실제 MySQL로 확인한다.
@Import({PaymentEventServiceImpl.class, ProcessedEventRepositoryImpl.class,
    OrderPaymentServiceImpl.class, OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponQueryServiceImpl.class,
    OrderCouponRepositoryImpl.class, OrderEventPublishServiceImpl.class,
    OutboxEventRepositoryImpl.class})
class PaymentEventIntegrationTest extends MySqlIntegrationTest {

  @Autowired
  private PaymentEventService paymentEventService;

  @Autowired
  private OrderCommandService orderCommandService;

  @MockitoSpyBean
  private OrderEventPublishService orderEventPublishService;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 결제_승인을_받으면_주문이_결제_완료되고_적용_쿠폰을_담은_OrderPaid가_남는다() {
    Order order = saveOrder();

    paymentEventService.handle(approved(order, FINAL_AMOUNT));

    assertThat(status(jdbcTemplate, order)).isEqualTo("PAID");
    String payload = jdbcTemplate.queryForObject("SELECT payload FROM order_outbox"
            + " WHERE aggregate_uuid = ? AND event_type = 'OrderPaid'", String.class,
        order.getOrderUuid().toString());
    OrderPaidEvent paid = EventJson.fromJson(payload, OrderPaidEvent.class).payload();
    assertThat(paid.paidAmount()).isEqualTo(FINAL_AMOUNT);
    assertThat(paid.coupons()).singleElement()
        .satisfies(coupon -> assertThat(coupon.shopUuid())
            .isEqualTo(order.getShops().get(0).getShopUuid().toString()));
  }

  @Test
  void 결제_실패를_받으면_주문이_취소되고_OrderCanceled가_남는다() {
    Order order = saveOrder();

    paymentEventService.handle(failed(order));

    assertThat(status(jdbcTemplate, order)).isEqualTo("CANCELED");
    assertThat(countEvents(jdbcTemplate, order, "OrderCanceled")).isOne();
  }

  @Test
  void 승인_금액이_다르면_주문은_그대로이고_처리_기록만_남는다() {
    Order order = saveOrder();
    String message = approved(order, FINAL_AMOUNT + 1);

    paymentEventService.handle(message);

    assertThat(status(jdbcTemplate, order)).isEqualTo("CREATED");
    assertThat(countEvents(jdbcTemplate, order, "OrderPaid")).isZero();
    assertThat(countProcessed(message)).isOne();
  }

  @Test
  void 결과_이벤트_저장에_실패하면_주문과_처리_기록이_모두_롤백되어_다시_받을_수_있다() {
    Order order = saveOrder();
    String message = approved(order, FINAL_AMOUNT);
    OrderEventPublishService spy = AopTestUtils.getUltimateTargetObject(orderEventPublishService);
    doThrow(new IllegalStateException("outbox 저장 실패")).when(spy).publish(any());

    assertThatThrownBy(() -> paymentEventService.handle(message))
        .isInstanceOf(IllegalStateException.class);

    assertThat(status(jdbcTemplate, order)).isEqualTo("CREATED");
    assertThat(countProcessed(message)).isZero();
  }

  private Order saveOrder() {
    return PaymentEventFixture.saveOrder(orderCommandService, transactionManager);
  }

  private long countProcessed(String message) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM order_processed_events WHERE event_id = ?", Long.class,
        EventJson.readEventId(message));
  }
}
