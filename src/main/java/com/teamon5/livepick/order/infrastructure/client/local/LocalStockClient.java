package com.teamon5.livepick.order.infrastructure.client.local;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.application.client.StockClient;
import com.teamon5.livepick.order.application.client.dto.ProductOptionRef;
import com.teamon5.livepick.order.application.client.dto.StockItem;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

// product-service 재고 API(PR-1·PR-2)가 생기기 전까지 로컬에서 쓰는 메모리 재고다.
// 재고 확인과 차감이 한 번에 일어나야 하므로 두 메서드를 같은 락으로 묶는다.
@Component
@Profile("local")
public class LocalStockClient implements StockClient {

  public static final int KNIT_STOCK = 10;
  public static final int MUG_STOCK = 100;

  private final Map<ProductOptionRef, Integer> stocks = new HashMap<>(Map.of(
      new ProductOptionRef(LocalProductClient.KNIT, LocalProductClient.KNIT_IVORY_M), KNIT_STOCK,
      new ProductOptionRef(LocalProductClient.MUG, null), MUG_STOCK,
      new ProductOptionRef(LocalProductClient.SOLD_OUT, null), 0));
  private final Map<UUID, List<StockItem>> reservations = new HashMap<>();

  @Override
  public synchronized void reserve(UUID orderUuid, List<StockItem> items) {
    if (reservations.containsKey(orderUuid)) {
      return;
    }
    Map<ProductOptionRef, Integer> requested = new HashMap<>();
    items.forEach(item -> requested.merge(item.ref(), item.quantity(), Integer::sum));
    requested.forEach((ref, quantity) -> {
      if (stocks.getOrDefault(ref, 0) < quantity) {
        throw new BusinessException(OrderErrorCode.OUT_OF_STOCK);
      }
    });
    requested.forEach((ref, quantity) -> stocks.merge(ref, -quantity, Integer::sum));
    reservations.put(orderUuid, List.copyOf(items));
  }

  @Override
  public synchronized void release(UUID orderUuid) {
    List<StockItem> items = reservations.remove(orderUuid);
    if (items != null) {
      items.forEach(item -> stocks.merge(item.ref(), item.quantity(), Integer::sum));
    }
  }
}
