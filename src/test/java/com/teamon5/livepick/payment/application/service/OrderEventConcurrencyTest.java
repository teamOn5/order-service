package com.teamon5.livepick.payment.application.service;

import static com.teamon5.livepick.payment.application.service.OrderCreatedFixture.FINAL_AMOUNT;
import static com.teamon5.livepick.payment.application.service.OrderCreatedFixture.message;
import static com.teamon5.livepick.payment.application.service.OrderCreatedFixture.orderCreated;
import static org.assertj.core.api.Assertions.assertThat;

import com.msa.common.event.EventJson;
import com.msa.common.event.order.OrderCreatedEvent;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentProcessedEventRepositoryImpl;
import com.teamon5.livepick.payment.infrastructure.repository.PaymentRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Import({OrderEventServiceImpl.class, PaymentProcessedEventRepositoryImpl.class,
    PaymentRepositoryImpl.class})
class OrderEventConcurrencyTest extends MySqlIntegrationTest {

  private static final int DELIVERY_COUNT = 10;

  @Autowired
  private OrderEventService orderEventService;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @MockitoBean
  private PaymentCancelService paymentCancelService;

  @Test
  void 같은_이벤트를_동시에_여러_번_받아도_결제는_한_건이다() throws Exception {
    String orderUuid = UUID.randomUUID().toString();
    String message = message(orderCreated(orderUuid, FINAL_AMOUNT));

    List<Throwable> results = ConcurrentRunner.run(deliveries(List.of(message)));

    assertThat(results).containsOnlyNulls();
    assertThat(paymentCount(orderUuid)).isOne();
  }

  // 유니크 위반으로 실패한 쪽은 Consumer가 다시 처리하는 것처럼 한 번 더 처리한다.
  @Test
  void 같은_주문을_다른_eventId로_동시에_받아도_결제는_한_건이다() throws Exception {
    String orderUuid = UUID.randomUUID().toString();
    OrderCreatedEvent event = orderCreated(orderUuid, FINAL_AMOUNT);
    List<String> messages = new ArrayList<>();
    for (int i = 0; i < DELIVERY_COUNT; i++) {
      messages.add(message(event));
    }

    List<Throwable> results = ConcurrentRunner.run(deliveries(messages));
    for (int i = 0; i < results.size(); i++) {
      if (results.get(i) != null) {
        assertThat(results.get(i)).isInstanceOf(DataIntegrityViolationException.class);
        orderEventService.handle(messages.get(i));
      }
    }

    assertThat(paymentCount(orderUuid)).isOne();
    assertThat(jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM payment_processed_events WHERE event_id IN ("
            + String.join(",", messages.stream().map(m -> "?").toList()) + ")",
        Long.class, messages.stream()
            .map(EventJson::readEventId).toArray()))
        .isEqualTo(DELIVERY_COUNT);
  }

  private List<Callable<Void>> deliveries(List<String> messages) {
    List<Callable<Void>> deliveries = new ArrayList<>();
    for (int i = 0; i < DELIVERY_COUNT; i++) {
      String message = messages.get(i % messages.size());
      deliveries.add(() -> {
        orderEventService.handle(message);
        return null;
      });
    }
    return deliveries;
  }

  private long paymentCount(String orderUuid) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM payments WHERE order_uuid = ?", Long.class, orderUuid);
  }
}
