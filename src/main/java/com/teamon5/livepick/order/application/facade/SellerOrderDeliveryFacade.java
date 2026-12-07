package com.teamon5.livepick.order.application.facade;

import com.teamon5.livepick.order.application.service.OrderDeliveryService;
import com.teamon5.livepick.order.application.service.ShopPermissionService;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.model.OrderShop;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 쇼핑몰 관리자 권한은 shop-service 호출이라 배송 변경 트랜잭션을 열기 전에 확인한다.
@Component
@RequiredArgsConstructor
public class SellerOrderDeliveryFacade {

  private final ShopPermissionService shopPermissionService;
  private final OrderDeliveryService orderDeliveryService;

  public OrderShop updateDelivery(UUID accountUuid, UUID shopUuid, UUID orderShopUuid,
      DeliveryStatus deliveryStatus, String courierCompany, String trackingNumber) {
    shopPermissionService.validateShopAdmin(accountUuid, shopUuid);
    return orderDeliveryService.updateDelivery(shopUuid, orderShopUuid, deliveryStatus,
        courierCompany, trackingNumber);
  }
}
