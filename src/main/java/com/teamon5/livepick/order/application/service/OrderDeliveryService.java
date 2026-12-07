package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.model.OrderShop;
import java.util.UUID;

public interface OrderDeliveryService {

  // 쇼핑몰 주문을 발송(송장 등록·수정)하거나 배송 완료로 바꾸고 OrderDeliveryUpdated를 남긴다.
  // 쇼핑몰 관리자 권한은 호출하는 쪽이 먼저 확인한다.
  OrderShop updateDelivery(UUID shopUuid, UUID orderShopUuid, DeliveryStatus deliveryStatus,
      String courierCompany, String trackingNumber);
}
