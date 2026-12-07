package com.teamon5.livepick.order.application.facade;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.service.OrderCancelService;
import com.teamon5.livepick.order.application.service.ShopPermissionService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class SellerOrderCancelFacadeTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID SHOP = UUID.randomUUID();
  private static final UUID ORDER_SHOP = UUID.randomUUID();

  private final ShopPermissionService permissionService = mock(ShopPermissionService.class);
  private final OrderCancelService cancelService = mock(OrderCancelService.class);
  private final SellerOrderCancelFacade facade =
      new SellerOrderCancelFacade(permissionService, cancelService);

  @Test
  void 권한을_먼저_확인한_뒤_취소를_요청한다() {
    facade.requestCancel(ACCOUNT, SHOP, ORDER_SHOP, "재고 소진");

    InOrder order = inOrder(permissionService, cancelService);
    order.verify(permissionService).validateShopAdmin(ACCOUNT, SHOP);
    order.verify(cancelService).requestSellerCancel(SHOP, ORDER_SHOP, "재고 소진");
  }

  @Test
  void 권한이_없으면_취소를_요청하지_않는다() {
    doThrow(new BusinessException(CommonErrorCode.FORBIDDEN))
        .when(permissionService).validateShopAdmin(ACCOUNT, SHOP);

    assertThatThrownBy(() -> facade.requestCancel(ACCOUNT, SHOP, ORDER_SHOP, "재고 소진"))
        .isInstanceOf(BusinessException.class);

    verifyNoInteractions(cancelService);
  }
}
