package com.teamon5.livepick.order.application.client;

import com.teamon5.livepick.order.application.client.dto.StockItem;
import java.util.List;
import java.util.UUID;

public interface StockClient {

  // 전부 잡거나 전부 실패한다. 하나라도 모자라면 OUT_OF_STOCK을 던진다.
  // 같은 orderUuid로 다시 요청하면 다시 차감하지 않는다.
  void reserve(UUID orderUuid, List<StockItem> items);

  // 주문의 예약을 모두 해제한다. 이미 해제했거나 예약이 없어도 성공한다.
  void release(UUID orderUuid);
}
