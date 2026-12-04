package com.teamon5.livepick.order.application.service;

import com.msa.common.core.page.PageResult;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.model.SellerOrder;
import java.time.LocalDate;
import java.util.UUID;

public interface SellerOrderQueryService {

  PageResult<SellerOrder> getShopOrders(UUID accountUuid, UUID shopUuid, OrderStatus orderStatus,
      DeliveryStatus deliveryStatus, LocalDate from, LocalDate to, int page, int size);

  SellerOrder getShopOrder(UUID accountUuid, UUID shopUuid, UUID orderShopUuid);
}
