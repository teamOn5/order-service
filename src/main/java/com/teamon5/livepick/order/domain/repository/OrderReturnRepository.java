package com.teamon5.livepick.order.domain.repository;

import com.teamon5.livepick.order.domain.model.OrderReturn;
import java.util.Optional;
import java.util.UUID;

public interface OrderReturnRepository {

  OrderReturn save(OrderReturn orderReturn);

  Optional<OrderReturn> findByReturnUuid(UUID returnUuid);

  // 쇼핑몰 묶음에서 아직 끝나지 않은(신청·승인) 반품이다. 주문 상태 전이로 동시에 하나만 생긴다.
  Optional<OrderReturn> findOpenByOrderShopUuid(UUID orderShopUuid);
}
