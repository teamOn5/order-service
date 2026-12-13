package com.teamon5.livepick.order.domain.repository;

import com.teamon5.livepick.order.domain.model.OrderReturn;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderReturnRepository {

  OrderReturn save(OrderReturn orderReturn);

  Optional<OrderReturn> findByReturnUuid(UUID returnUuid);

  // 쇼핑몰 묶음에서 아직 끝나지 않은(신청·승인) 반품이다. 주문 상태 전이로 동시에 하나만 생긴다.
  Optional<OrderReturn> findOpenByOrderShopUuid(UUID orderShopUuid);

  // 쇼핑몰 묶음들의 반품 신청 전체를 최신순으로 준다. 거절 뒤 다시 신청하면 여러 건이다.
  List<OrderReturn> findAllByOrderShopUuids(Collection<UUID> orderShopUuids);

  // 쇼핑몰 묶음의 가장 최근 반품 신청이다. 끝난 신청도 포함한다.
  Optional<OrderReturn> findLatestByOrderShopUuid(UUID orderShopUuid);
}
