package com.teamon5.livepick.ordercompensation.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.ordercompensation.domain.enums.CompensationAction;
import com.teamon5.livepick.ordercompensation.domain.enums.CompensationTarget;
import com.teamon5.livepick.ordercompensation.domain.model.OrderCompensation;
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
@Import(OrderCompensationRepositoryImpl.class)
class OrderCompensationRepositoryImplTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 10, 0);

  @Autowired
  private OrderCompensationRepositoryImpl orderCompensationRepository;

  @Autowired
  private TestEntityManager entityManager;

  @Test
  void 보상_작업을_저장하고_실패_기록까지_같은_값으로_조회한다() {
    OrderCompensation saved = orderCompensationRepository.save(OrderCompensation.create(
        UUID.randomUUID(), CompensationTarget.COUPON, CompensationAction.RELEASE,
        "{\"issuedCouponUuids\":[]}", NOW));

    saved.recordFailure("coupon-service 503", NOW);
    orderCompensationRepository.save(saved);
    entityManager.flush();
    entityManager.clear();
    OrderCompensation found = orderCompensationRepository
        .findByCompensationUuid(saved.getCompensationUuid()).orElseThrow();

    assertThat(found).usingRecursiveComparison().isEqualTo(saved);
    assertThat(found.getRetryCount()).isEqualTo(1);
    assertThat(found.getNextRetryAt()).isEqualTo(NOW.plusSeconds(10));
  }
}
