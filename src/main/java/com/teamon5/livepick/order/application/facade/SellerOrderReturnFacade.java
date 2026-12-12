package com.teamon5.livepick.order.application.facade;

import com.teamon5.livepick.order.application.service.OrderReturnService;
import com.teamon5.livepick.order.application.service.ShopPermissionService;
import com.teamon5.livepick.order.domain.model.OrderReturn;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 쇼핑몰 관리자 권한은 shop-service 호출이라 반품 트랜잭션을 열기 전에 확인한다.
@Component
@RequiredArgsConstructor
public class SellerOrderReturnFacade {

  private final ShopPermissionService shopPermissionService;
  private final OrderReturnService orderReturnService;

  public OrderReturn get(UUID accountUuid, UUID shopUuid, UUID orderShopUuid) {
    shopPermissionService.validateShopAdmin(accountUuid, shopUuid);
    return orderReturnService.getSellerReturn(shopUuid, orderShopUuid);
  }

  public OrderReturn approve(UUID accountUuid, UUID shopUuid, UUID orderShopUuid) {
    shopPermissionService.validateShopAdmin(accountUuid, shopUuid);
    return orderReturnService.approveReturn(shopUuid, orderShopUuid);
  }

  public OrderReturn reject(UUID accountUuid, UUID shopUuid, UUID orderShopUuid,
      String rejectReason) {
    shopPermissionService.validateShopAdmin(accountUuid, shopUuid);
    return orderReturnService.rejectReturn(shopUuid, orderShopUuid, rejectReason);
  }
}
