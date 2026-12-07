package com.teamon5.livepick.order.application.facade;

import com.teamon5.livepick.order.application.dto.OrderCancelResult;
import com.teamon5.livepick.order.application.service.OrderCancelService;
import com.teamon5.livepick.order.application.service.ShopPermissionService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 쇼핑몰 관리자 권한은 shop-service 호출이라 취소 트랜잭션을 열기 전에 확인한다.
@Component
@RequiredArgsConstructor
public class SellerOrderCancelFacade {

  private final ShopPermissionService shopPermissionService;
  private final OrderCancelService orderCancelService;

  public OrderCancelResult requestCancel(UUID accountUuid, UUID shopUuid, UUID orderShopUuid,
      String reasonDetail) {
    shopPermissionService.validateShopAdmin(accountUuid, shopUuid);
    return orderCancelService.requestSellerCancel(shopUuid, orderShopUuid, reasonDetail);
  }
}
