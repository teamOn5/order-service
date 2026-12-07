package com.teamon5.livepick.order.application.facade;

import com.msa.common.core.page.PageResult;
import com.teamon5.livepick.order.application.service.SellerOrderQueryService;
import com.teamon5.livepick.order.application.service.ShopPermissionService;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.SellerOrder;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 쇼핑몰 관리자 권한은 shop-service 호출이라 조회 트랜잭션을 열기 전에 확인한다.
@Component
@RequiredArgsConstructor
public class SellerOrderQueryFacade {

  private final ShopPermissionService shopPermissionService;
  private final SellerOrderQueryService sellerOrderQueryService;

  public PageResult<SellerOrder> getShopOrders(UUID accountUuid, UUID shopUuid,
      OrderStatus orderStatus, DeliveryStatus deliveryStatus, LocalDate from, LocalDate to,
      int page, int size) {
    shopPermissionService.validateShopAdmin(accountUuid, shopUuid);
    return sellerOrderQueryService.getShopOrders(accountUuid, shopUuid, orderStatus,
        deliveryStatus, from, to, page, size);
  }

  public SellerOrder getShopOrder(UUID accountUuid, UUID shopUuid, UUID orderShopUuid) {
    shopPermissionService.validateShopAdmin(accountUuid, shopUuid);
    return sellerOrderQueryService.getShopOrder(accountUuid, shopUuid, orderShopUuid);
  }
}
