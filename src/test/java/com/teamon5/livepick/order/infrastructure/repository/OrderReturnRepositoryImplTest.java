package com.teamon5.livepick.order.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.PickupMethod;
import com.teamon5.livepick.order.domain.enums.ReturnReason;
import com.teamon5.livepick.order.domain.enums.ReturnStatus;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderReturn;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@ActiveProfiles("test")
@Import(OrderReturnRepositoryImpl.class)
class OrderReturnRepositoryImplTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 10, 0);

  @Autowired
  private OrderReturnRepositoryImpl orderReturnRepository;

  private final Order order = newOrder();
  private final OrderShop shop = order.getShops().get(0);

  @Test
  void 반품을_저장하면_같은_값으로_복원된다() {
    OrderReturn saved = orderReturnRepository.save(OrderReturn.create(order, shop,
        ReturnReason.CHANGE_OF_MIND, "색상이 달라요", PickupMethod.COURIER_PICKUP, "문 앞", NOW));

    OrderReturn found = orderReturnRepository.findByReturnUuid(saved.getReturnUuid())
        .orElseThrow();

    assertThat(found.getId()).isNotNull();
    assertThat(found).usingRecursiveComparison().ignoringFields("id").isEqualTo(saved);
    assertThat(found.getReturnFee()).isEqualTo(OrderReturn.BUYER_FAULT_RETURN_FEE);
  }

  @Test
  void 처리_결과가_저장된다() {
    OrderReturn saved = orderReturnRepository.save(create());
    saved.reject("사용 흔적이 있습니다.", NOW.plusHours(1));

    orderReturnRepository.save(saved);

    OrderReturn found = orderReturnRepository.findByReturnUuid(saved.getReturnUuid())
        .orElseThrow();
    assertThat(found.getStatus()).isEqualTo(ReturnStatus.REJECTED);
    assertThat(found.getRejectReason()).isEqualTo("사용 흔적이 있습니다.");
    assertThat(found.getDecidedAt()).isEqualTo(NOW.plusHours(1));
  }

  @Test
  void 끝나지_않은_반품만_쇼핑몰_묶음으로_찾는다() {
    OrderReturn rejected = create();
    rejected.reject("사용 흔적", NOW);
    orderReturnRepository.save(rejected);
    assertThat(orderReturnRepository.findOpenByOrderShopUuid(shop.getOrderShopUuid())).isEmpty();

    OrderReturn approved = create();
    approved.approve(NOW);
    orderReturnRepository.save(approved);

    assertThat(orderReturnRepository.findOpenByOrderShopUuid(shop.getOrderShopUuid()))
        .hasValueSatisfying(found ->
            assertThat(found.getReturnUuid()).isEqualTo(approved.getReturnUuid()));
    assertThat(orderReturnRepository.findOpenByOrderShopUuid(UUID.randomUUID())).isEmpty();
  }

  private OrderReturn create() {
    return OrderReturn.create(order, shop, ReturnReason.DAMAGED, null, PickupMethod.SELF_SEND,
        null, NOW);
  }

  private static Order newOrder() {
    OrderItem item = OrderItem.create(UUID.randomUUID(), null, null,
        PurchaseSource.productPage(), new ProductSnapshot("머그", null, null, null), 10_000L,
        10_000L, 1, 0L);
    OrderShop shop = OrderShop.create(UUID.randomUUID(), "쇼핑몰", null, 3_000L, null, null,
        List.of(item));
    return Order.create(UUID.randomUUID(), "key-1", "ORD-1", OrderSource.DIRECT, null,
        new Receiver("홍길동", "010-1234-5678", "06236", "서울시", null, null, null),
        List.of(shop), NOW);
  }
}
