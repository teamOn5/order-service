package com.teamon5.livepick.order.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.msa.common.core.page.PageResult;
import com.teamon5.livepick.order.application.dto.OrderPeriod;
import com.teamon5.livepick.order.domain.enums.DeliveryStatus;
import com.teamon5.livepick.order.domain.enums.OrderStatus;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.SellerOrder;
import com.teamon5.livepick.order.domain.repository.OrderRepository;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 조회는 쇼핑몰 관리자 권한을 확인하지 않는다(convention 판매자 API 권한 확인). 로그인만 확인한다.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SellerOrderQueryServiceImpl implements SellerOrderQueryService {

  private final OrderRepository orderRepository;

  @Override
  public PageResult<SellerOrder> getShopOrders(UUID accountUuid, UUID shopUuid,
      OrderStatus orderStatus, DeliveryStatus deliveryStatus, LocalDate from, LocalDate to,
      int page, int size) {
    requireAccount(accountUuid);
    OrderPeriod period = OrderPeriod.of(from, to);
    return orderRepository.findAllByShopAfterPayment(shopUuid, orderStatus, deliveryStatus,
        period.from(), period.to(), page, size);
  }

  // 결제 전 주문은 판매자가 처리할 대상이 아니므로 목록과 같이 없는 주문으로 응답한다.
  @Override
  public SellerOrder getShopOrder(UUID accountUuid, UUID shopUuid, UUID orderShopUuid) {
    requireAccount(accountUuid);
    return orderRepository.findByShopAndOrderShopUuid(shopUuid, orderShopUuid)
        .filter(order -> order.shop().getDeliveryStatus() != DeliveryStatus.BEFORE_PAYMENT)
        .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
  }

  private static void requireAccount(UUID accountUuid) {
    if (accountUuid == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
  }
}
