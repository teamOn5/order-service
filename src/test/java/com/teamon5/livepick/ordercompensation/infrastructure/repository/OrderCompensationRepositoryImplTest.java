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

  @Test
  void 다음_시도_시각이_지난_PENDING_건만_이른_순으로_가져온다() {
    UUID order = UUID.randomUUID();
    OrderCompensation later = save(order, CompensationTarget.COUPON, NOW.minusSeconds(1));
    OrderCompensation earlier = save(order, CompensationTarget.PRODUCT_STOCK,
        NOW.minusMinutes(5));
    save(UUID.randomUUID(), CompensationTarget.COUPON, NOW.plusSeconds(1));
    OrderCompensation done = save(UUID.randomUUID(), CompensationTarget.COUPON,
        NOW.minusMinutes(1));
    done.markSucceeded();
    orderCompensationRepository.save(done);
    entityManager.flush();

    assertThat(orderCompensationRepository.findDue(NOW, 50))
        .extracting(OrderCompensation::getCompensationUuid)
        .containsSubsequence(earlier.getCompensationUuid(), later.getCompensationUuid())
        .doesNotContain(done.getCompensationUuid());
    assertThat(orderCompensationRepository.findDue(NOW, 1)).hasSize(1);
  }

  @Test
  void 선점하면_다음_시도_시각이_임대_끝으로_미뤄져_다시_선점할_수_없다() {
    OrderCompensation due = save(UUID.randomUUID(), CompensationTarget.COUPON, NOW);
    entityManager.flush();

    boolean first = orderCompensationRepository.claim(due.getCompensationUuid(), NOW,
        NOW.plusMinutes(1));
    boolean second = orderCompensationRepository.claim(due.getCompensationUuid(), NOW,
        NOW.plusMinutes(1));

    assertThat(first).isTrue();
    assertThat(second).isFalse();
    OrderCompensation found = orderCompensationRepository
        .findByCompensationUuid(due.getCompensationUuid()).orElseThrow();
    assertThat(found.getNextRetryAt()).isEqualTo(NOW.plusMinutes(1));
    assertThat(orderCompensationRepository.claim(due.getCompensationUuid(),
        NOW.plusMinutes(1), NOW.plusMinutes(2))).isTrue();
  }

  @Test
  void 끝난_건이나_아직_시각이_안_된_건은_선점할_수_없다() {
    OrderCompensation done = save(UUID.randomUUID(), CompensationTarget.COUPON, NOW);
    done.markSucceeded();
    orderCompensationRepository.save(done);
    OrderCompensation notYet = save(UUID.randomUUID(), CompensationTarget.COUPON,
        NOW.plusSeconds(1));
    entityManager.flush();

    assertThat(orderCompensationRepository.claim(done.getCompensationUuid(), NOW,
        NOW.plusMinutes(1))).isFalse();
    assertThat(orderCompensationRepository.claim(notYet.getCompensationUuid(), NOW,
        NOW.plusMinutes(1))).isFalse();
  }

  private OrderCompensation save(UUID orderUuid, CompensationTarget target,
      LocalDateTime nextRetryAt) {
    return orderCompensationRepository.save(OrderCompensation.create(orderUuid, target,
        CompensationAction.RELEASE, "{\"orderUuid\":\"" + orderUuid + "\"}", nextRetryAt));
  }
}
