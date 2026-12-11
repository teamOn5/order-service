package com.teamon5.livepick.order.infrastructure.client.product;

import com.teamon5.livepick.order.application.client.dto.StockItem;
import java.util.List;
import java.util.UUID;

public record StockReserveRequest(UUID orderUuid, List<Item> items) {

  public static StockReserveRequest of(UUID orderUuid, List<StockItem> items) {
    return new StockReserveRequest(orderUuid, items.stream()
        .map(item -> new Item(item.ref().productUuid(), item.ref().optionCombinationUuid(),
            item.quantity()))
        .toList());
  }

  // 옵션이 없는 상품이면 optionCombinationUuid가 null이다.
  public record Item(UUID productUuid, UUID optionCombinationUuid, int quantity) {
  }
}
