package com.teamon5.livepick.payment.application.service;

import static com.teamon5.livepick.payment.application.service.OrderCreatedFixture.FINAL_AMOUNT;
import static com.teamon5.livepick.payment.application.service.OrderCreatedFixture.message;
import static com.teamon5.livepick.payment.application.service.OrderCreatedFixture.orderCreated;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.msa.common.event.EventJson;
import com.msa.common.event.order.OrderCreatedEvent;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentProcessedEventRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentRepositoryImpl;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Import({OrderEventServiceImpl.class, PaymentProcessedEventRepositoryImpl.class,
    PaymentRepositoryImpl.class})
class OrderEventServiceIntegrationTest extends MySqlIntegrationTest {

  @Autowired
  private OrderEventService orderEventService;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @MockitoBean
  private PaymentCancelService paymentCancelService;

  @Test
  void 주문_생성을_받으면_결제_대기와_처리_기록이_함께_저장된다() {
    String orderUuid = UUID.randomUUID().toString();
    String message = message(orderCreated(orderUuid, FINAL_AMOUNT));

    orderEventService.handle(message);

    assertThat(jdbcTemplate.queryForObject(
        "SELECT status FROM payments WHERE order_uuid = ?", String.class, orderUuid))
        .isEqualTo("READY");
    assertThat(processedCount(EventJson.readEventId(message))).isOne();
  }

  @Test
  void 같은_이벤트를_두_번_받아도_결제는_한_건이다() {
    String orderUuid = UUID.randomUUID().toString();
    String message = message(orderCreated(orderUuid, FINAL_AMOUNT));

    orderEventService.handle(message);
    orderEventService.handle(message);

    assertThat(paymentCount(orderUuid)).isOne();
  }

  @Test
  void 같은_주문이_다른_eventId로_다시_와도_결제는_한_건이다() {
    String orderUuid = UUID.randomUUID().toString();
    OrderCreatedEvent event = orderCreated(orderUuid, FINAL_AMOUNT);

    orderEventService.handle(message(event));
    orderEventService.handle(message(event));

    assertThat(paymentCount(orderUuid)).isOne();
  }

  @Test
  void 결제를_만들지_못하면_처리_기록도_남기지_않는다() {
    String orderUuid = UUID.randomUUID().toString();
    String message = message(orderCreated(orderUuid, 0L));

    assertThatThrownBy(() -> orderEventService.handle(message))
        .isInstanceOf(BusinessException.class);

    assertThat(paymentCount(orderUuid)).isZero();
    assertThat(processedCount(EventJson.readEventId(message))).isZero();
  }

  private long paymentCount(String orderUuid) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM payments WHERE order_uuid = ?", Long.class, orderUuid);
  }

  private long processedCount(String eventId) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM payment_processed_events WHERE event_id = ?", Long.class,
        eventId);
  }
}
