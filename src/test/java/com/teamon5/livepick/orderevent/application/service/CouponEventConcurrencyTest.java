package com.teamon5.livepick.orderevent.application.service;

import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.countEvents;
import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.status;
import static org.assertj.core.api.Assertions.assertThat;

import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventJson;
import com.msa.common.event.coupon.CouponReservationCanceledEvent;
import com.teamon5.livepick.order.application.service.OrderCancelServiceImpl;
import com.teamon5.livepick.order.application.service.OrderCommandService;
import com.teamon5.livepick.order.application.service.OrderCommandServiceImpl;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.ProcessedEventRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Import({CouponEventServiceImpl.class, ProcessedEventRepositoryImpl.class,
    OrderCancelServiceImpl.class, OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class CouponEventConcurrencyTest extends MySqlIntegrationTest {

  private static final int COUPON_COUNT = 3;
  private static final int DELIVERY_COUNT = 3;

  @Autowired
  private CouponEventService couponEventService;

  @Autowired
  private OrderCommandService orderCommandService;

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  // 쿠폰마다 다른 이벤트가 오고 같은 이벤트도 중복으로 온다.
  // 늦은 쪽이 낙관적 락으로 실패하면 Consumer가 다시 처리하는 것처럼 한 번 더 처리한다.
  @RepeatedTest(3)
  void 쿠폰_여러_장의_예약_취소가_동시에_와도_취소_요청은_한_건만_남는다() throws Exception {
    Order order = savePaidOrder();
    List<String> messages = new ArrayList<>();
    for (int i = 0; i < COUPON_COUNT; i++) {
      String message = reservationCanceled(order);
      for (int j = 0; j < DELIVERY_COUNT; j++) {
        messages.add(message);
      }
    }
    List<Callable<Void>> deliveries = messages.stream()
        .<Callable<Void>>map(message -> () -> {
          couponEventService.handle(message);
          return null;
        })
        .toList();

    List<Throwable> results = ConcurrentRunner.run(deliveries);
    for (int i = 0; i < results.size(); i++) {
      if (results.get(i) != null) {
        couponEventService.handle(messages.get(i));
      }
    }

    assertThat(status(jdbcTemplate, order)).isEqualTo("CANCEL_REQUESTED");
    assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isOne();
  }

  private Order savePaidOrder() {
    Order order = PaymentEventFixture.saveOrder(orderCommandService, transactionManager);
    return new TransactionTemplate(transactionManager).execute(status -> {
      Order found = orderRepository.findByOrderUuid(order.getOrderUuid()).orElseThrow();
      found.markPaid(LocalDateTime.now().withNano(0));
      return orderRepository.save(found);
    });
  }

  private static String reservationCanceled(Order order) {
    return EventJson.toJson(EventEnvelope.of(new CouponReservationCanceledEvent(
        order.getOrderUuid(), UUID.randomUUID(), UUID.randomUUID(),
        "PAID_AFTER_RESERVATION_RELEASED", Instant.now())));
  }
}
