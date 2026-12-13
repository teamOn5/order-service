package com.teamon5.livepick.orderevent.application.service;

import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.countEvents;
import static com.teamon5.livepick.orderevent.application.service.PaymentEventFixture.status;
import static org.assertj.core.api.Assertions.assertThat;

import com.msa.common.event.EventEnvelope;
import com.msa.common.event.EventJson;
import com.msa.common.event.auth.AccountWithdrawnEvent;
import com.teamon5.livepick.order.application.service.OrderCancelServiceImpl;
import com.teamon5.livepick.order.application.service.OrderCommandService;
import com.teamon5.livepick.order.application.service.OrderCommandServiceImpl;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.order.infrastructure.repository.OrderRepositoryImpl;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponCommandServiceImpl;
import com.teamon5.livepick.ordercoupon.infrastructure.repository.OrderCouponRepositoryImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.OutboxEventRepositoryImpl;
import com.teamon5.livepick.orderevent.infrastructure.repository.ProcessedEventRepositoryImpl;
import com.teamon5.livepick.support.ConcurrentRunner;
import com.teamon5.livepick.support.MySqlIntegrationTest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Import({AuthEventServiceImpl.class, ProcessedEventRepositoryImpl.class,
    OrderCancelServiceImpl.class, OrderCommandServiceImpl.class, OrderRepositoryImpl.class,
    OrderCouponCommandServiceImpl.class, OrderCouponRepositoryImpl.class,
    OrderEventPublishServiceImpl.class, OutboxEventRepositoryImpl.class})
class AuthEventConcurrencyTest extends MySqlIntegrationTest {

  private static final int DELIVERY_COUNT = 5;

  @Autowired
  private AuthEventService authEventService;

  @Autowired
  private OrderCommandService orderCommandService;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  // 같은 탈퇴 이벤트가 여러 번 동시에 와도 처리 기록이 한 번만 남아 주문마다 취소 요청은 한 건이다.
  // 늦은 쪽이 실패하면 Consumer가 다시 처리하는 것처럼 한 번 더 처리한다.
  @RepeatedTest(3)
  void 같은_탈퇴_이벤트가_동시에_와도_주문마다_취소_요청은_한_건만_남는다() throws Exception {
    UUID accountUuid = UUID.randomUUID();
    Order first = saveOrder(accountUuid);
    Order second = saveOrder(accountUuid);
    String message = EventJson.toJson(EventEnvelope.of(
        new AccountWithdrawnEvent(accountUuid.toString(), Instant.now())));
    List<Callable<Void>> deliveries = Collections.nCopies(DELIVERY_COUNT, () -> {
      authEventService.handle(message);
      return null;
    });

    List<Throwable> results = ConcurrentRunner.run(deliveries);
    for (Throwable result : results) {
      if (result != null) {
        authEventService.handle(message);
      }
    }

    for (Order order : List.of(first, second)) {
      assertThat(status(jdbcTemplate, order)).isEqualTo("CANCEL_REQUESTED");
      assertThat(countEvents(jdbcTemplate, order, "OrderCancelRequested")).isOne();
    }
  }

  private Order saveOrder(UUID accountUuid) {
    OrderItem item = OrderItem.create(UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("머그", null, null, null), 10_000L,
        10_000L, 1, 0L);
    OrderShop shop = OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, 3_000L, null, null,
        List.of(item));
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    Order order = Order.create(accountUuid, "key-" + suffix, "ORD-" + suffix,
        OrderSource.DIRECT, null, new Receiver("홍길동", "010-1234-5678", "06236", "서울시",
            null, null, null), List.of(shop), LocalDateTime.now().withNano(0));
    return new TransactionTemplate(transactionManager)
        .execute(status -> orderCommandService.create(order, Map.of()));
  }
}
