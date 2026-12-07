package com.teamon5.livepick.orderevent.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.orderevent.domain.enums.OutboxStatus;
import com.teamon5.livepick.orderevent.domain.model.OutboxEvent;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@ActiveProfiles("test")
@Import(OutboxEventRepositoryImpl.class)
class OutboxEventRepositoryImplTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 10, 0);

  @Autowired
  private OutboxEventRepositoryImpl outboxEventRepository;

  @Autowired
  private TestEntityManager entityManager;

  @Test
  void 이벤트를_저장하고_발행_표시까지_같은_값으로_조회한다() {
    OutboxEvent saved = outboxEventRepository.save(OutboxEvent.create(UUID.randomUUID(),
        "OrderCreated", "ORDER", UUID.randomUUID(), "order.events", "{\"eventId\":\"x\"}", NOW));

    saved.markPublished(NOW.plusSeconds(1));
    outboxEventRepository.save(saved);
    entityManager.flush();
    entityManager.clear();
    OutboxEvent found = outboxEventRepository.findByEventId(saved.getEventId()).orElseThrow();

    assertThat(found).usingRecursiveComparison().isEqualTo(saved);
    assertThat(found.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
  }
}
