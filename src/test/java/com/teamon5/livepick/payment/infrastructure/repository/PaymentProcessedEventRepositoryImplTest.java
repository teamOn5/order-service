package com.teamon5.livepick.payment.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

// INSERT IGNORE는 MySQL 문법이라, 내장 DB로 바꾸지 않고 MySQL 호환 모드의 test 프로필 H2를 쓴다.
@DataJpaTest
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ActiveProfiles("test")
@Import(PaymentProcessedEventRepositoryImpl.class)
class PaymentProcessedEventRepositoryImplTest {

  @Autowired
  private PaymentProcessedEventRepositoryImpl paymentProcessedEventRepository;

  @Test
  void 처음_받은_이벤트만_처리_기록에_성공하고_같은_이벤트는_중복으로_판정한다() {
    UUID eventId = UUID.randomUUID();

    boolean first = paymentProcessedEventRepository.markProcessed(eventId, "OrderCreated");
    boolean second = paymentProcessedEventRepository.markProcessed(eventId, "OrderCreated");

    assertThat(first).isTrue();
    assertThat(second).isFalse();
    assertThat(paymentProcessedEventRepository.markProcessed(UUID.randomUUID(), "OrderCreated"))
        .isTrue();
  }
}
