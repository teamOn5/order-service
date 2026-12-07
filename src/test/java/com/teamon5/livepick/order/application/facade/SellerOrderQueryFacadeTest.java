package com.teamon5.livepick.order.application.facade;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.service.SellerOrderQueryService;
import com.teamon5.livepick.order.application.service.ShopPermissionService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class SellerOrderQueryFacadeTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID SHOP = UUID.randomUUID();
  private static final UUID ORDER_SHOP = UUID.randomUUID();

  private final ShopPermissionService permissionService = mock(ShopPermissionService.class);
  private final SellerOrderQueryService queryService = mock(SellerOrderQueryService.class);
  private final SellerOrderQueryFacade facade =
      new SellerOrderQueryFacade(permissionService, queryService);

  @Test
  void 권한을_먼저_확인한_뒤_주문을_조회한다() {
    facade.getShopOrders(ACCOUNT, SHOP, null, null, null, null, 0, 20);
    facade.getShopOrder(ACCOUNT, SHOP, ORDER_SHOP);

    InOrder order = inOrder(permissionService, queryService);
    order.verify(permissionService).validateShopAdmin(ACCOUNT, SHOP);
    order.verify(queryService).getShopOrders(ACCOUNT, SHOP, null, null, null, null, 0, 20);
    order.verify(permissionService).validateShopAdmin(ACCOUNT, SHOP);
    order.verify(queryService).getShopOrder(ACCOUNT, SHOP, ORDER_SHOP);
  }

  @Test
  void 권한이_없으면_주문을_조회하지_않는다() {
    doThrow(new BusinessException(CommonErrorCode.FORBIDDEN))
        .when(permissionService).validateShopAdmin(ACCOUNT, SHOP);

    assertThatThrownBy(() -> facade.getShopOrders(ACCOUNT, SHOP, null, null, null, null, 0, 20))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> facade.getShopOrder(ACCOUNT, SHOP, ORDER_SHOP))
        .isInstanceOf(BusinessException.class);

    verifyNoInteractions(queryService);
  }
}
