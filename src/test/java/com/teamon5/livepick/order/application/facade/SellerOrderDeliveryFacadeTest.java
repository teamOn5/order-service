package com.teamon5.livepick.order.application.facade;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.service.OrderDeliveryService;
import com.teamon5.livepick.order.application.service.ShopPermissionService;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class SellerOrderDeliveryFacadeTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID SHOP = UUID.randomUUID();
  private static final UUID ORDER_SHOP = UUID.randomUUID();

  private final ShopPermissionService permissionService = mock(ShopPermissionService.class);
  private final OrderDeliveryService deliveryService = mock(OrderDeliveryService.class);
  private final SellerOrderDeliveryFacade facade =
      new SellerOrderDeliveryFacade(permissionService, deliveryService);

  @Test
  void 권한을_먼저_확인한_뒤_배송을_바꾼다() {
    facade.updateDelivery(ACCOUNT, SHOP, ORDER_SHOP, DeliveryStatus.IN_DELIVERY, "CJ", "1234");

    InOrder order = inOrder(permissionService, deliveryService);
    order.verify(permissionService).validateShopAdmin(ACCOUNT, SHOP);
    order.verify(deliveryService).updateDelivery(SHOP, ORDER_SHOP, DeliveryStatus.IN_DELIVERY,
        "CJ", "1234");
  }

  @Test
  void 권한이_없으면_배송을_바꾸지_않는다() {
    doThrow(new BusinessException(CommonErrorCode.FORBIDDEN))
        .when(permissionService).validateShopAdmin(ACCOUNT, SHOP);

    assertThatThrownBy(() -> facade.updateDelivery(ACCOUNT, SHOP, ORDER_SHOP,
        DeliveryStatus.DELIVERED, null, null)).isInstanceOf(BusinessException.class);

    verifyNoInteractions(deliveryService);
  }
}
