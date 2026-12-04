package com.teamon5.livepick.order.infrastructure.client.local;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.application.client.dto.ProductOptionRef;
import com.teamon5.livepick.order.application.client.dto.StockItem;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.support.ConcurrentRunner;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class LocalStockClientTest {

  private static final ProductOptionRef KNIT =
      new ProductOptionRef(LocalProductClient.KNIT, LocalProductClient.KNIT_IVORY_M);
  private static final ProductOptionRef MUG = new ProductOptionRef(LocalProductClient.MUG, null);

  private final LocalStockClient client = new LocalStockClient();

  @Test
  void 하나라도_모자라면_아무것도_잡지_않는다() {
    UUID order = UUID.randomUUID();

    assertOutOfStock(() -> client.reserve(order, List.of(new StockItem(MUG, 1),
        new StockItem(KNIT, LocalStockClient.KNIT_STOCK + 1))));

    assertThatNoException().isThrownBy(() -> client.reserve(UUID.randomUUID(),
        List.of(new StockItem(MUG, LocalStockClient.MUG_STOCK))));
  }

  @Test
  void 같은_상품이_여러_줄이면_합친_수량으로_확인한다() {
    assertOutOfStock(() -> client.reserve(UUID.randomUUID(), List.of(new StockItem(KNIT, 6),
        new StockItem(KNIT, 5))));
  }

  @Test
  void 없는_상품이나_품절_상품은_예약할_수_없다() {
    assertOutOfStock(() -> client.reserve(UUID.randomUUID(),
        List.of(new StockItem(new ProductOptionRef(UUID.randomUUID(), null), 1))));
    assertOutOfStock(() -> client.reserve(UUID.randomUUID(),
        List.of(new StockItem(new ProductOptionRef(LocalProductClient.SOLD_OUT, null), 1))));
  }

  @Test
  void 해제하면_재고가_돌아오고_여러_번_해제해도_한_번만_돌아온다() {
    UUID first = UUID.randomUUID();
    client.reserve(first, List.of(new StockItem(KNIT, LocalStockClient.KNIT_STOCK)));
    assertOutOfStock(() -> client.reserve(UUID.randomUUID(), List.of(new StockItem(KNIT, 1))));

    client.release(first);
    client.release(first);
    client.release(UUID.randomUUID());

    client.reserve(UUID.randomUUID(), List.of(new StockItem(KNIT, LocalStockClient.KNIT_STOCK)));
    assertOutOfStock(() -> client.reserve(UUID.randomUUID(), List.of(new StockItem(KNIT, 1))));
  }

  @Test
  void 같은_주문을_동시에_여러_번_예약해도_한_번만_차감한다() throws Exception {
    UUID order = UUID.randomUUID();
    List<Callable<Void>> requests = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      requests.add(() -> {
        client.reserve(order, List.of(new StockItem(KNIT, 3)));
        return null;
      });
    }

    assertThat(ConcurrentRunner.run(requests)).containsOnlyNulls();

    client.reserve(UUID.randomUUID(),
        List.of(new StockItem(KNIT, LocalStockClient.KNIT_STOCK - 3)));
    assertOutOfStock(() -> client.reserve(UUID.randomUUID(), List.of(new StockItem(KNIT, 1))));
  }

  @Test
  void 재고보다_많은_주문이_동시에_오면_재고만큼만_성공한다() throws Exception {
    List<Callable<Void>> requests = new ArrayList<>();
    for (int i = 0; i < LocalStockClient.KNIT_STOCK * 2; i++) {
      requests.add(() -> {
        client.reserve(UUID.randomUUID(), List.of(new StockItem(KNIT, 1)));
        return null;
      });
    }

    List<Throwable> results = ConcurrentRunner.run(requests);

    assertThat(results).filteredOn(result -> result == null).hasSize(LocalStockClient.KNIT_STOCK);
    assertThat(results).filteredOn(result -> result != null)
        .hasSize(LocalStockClient.KNIT_STOCK)
        .allSatisfy(result -> assertThat(result).isInstanceOf(BusinessException.class)
            .extracting("errorCode").isEqualTo(OrderErrorCode.OUT_OF_STOCK));
  }

  private void assertOutOfStock(ThrowingCallable callable) {
    assertThatThrownBy(callable)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OrderErrorCode.OUT_OF_STOCK);
  }
}
