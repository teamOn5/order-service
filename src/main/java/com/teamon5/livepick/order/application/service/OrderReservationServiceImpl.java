package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.application.client.StockClient;
import com.teamon5.livepick.order.application.client.dto.StockItem;
import com.teamon5.livepick.ordercompensation.application.service.OrderCompensationCommandService;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import com.teamon5.livepick.ordercoupon.application.service.OrderCouponReservationService;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// 성공 응답을 받은 예약만 되돌린다. 응답을 못 받은 예약은 각 서비스의 예약 만료가 최종 안전장치다.
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderReservationServiceImpl implements OrderReservationService {

  private final StockClient stockClient;
  private final OrderCouponReservationService orderCouponReservationService;
  private final OrderCompensationCommandService orderCompensationCommandService;

  @Override
  public List<CouponDiscount> reserve(UUID orderUuid, UUID accountUuid, List<StockItem> stockItems,
      List<CouponReservation> coupons) {
    stockClient.reserve(orderUuid, stockItems);
    if (coupons.isEmpty()) {
      return List.of();
    }
    try {
      return orderCouponReservationService.reserve(orderUuid, accountUuid, coupons);
    } catch (RuntimeException e) {
      releaseAll(orderUuid, coupons.size() > 1);
      throw e;
    }
  }

  @Override
  public void releaseAll(UUID orderUuid, boolean couponsReserved) {
    releaseStockOrRecord(orderUuid);
    if (couponsReserved) {
      release(orderUuid, orderCouponReservationService::release,
          orderCompensationCommandService::recordCouponReleaseFailure);
    }
  }

  @Override
  public void releaseStock(UUID orderUuid) {
    stockClient.release(orderUuid);
  }

  private void releaseStockOrRecord(UUID orderUuid) {
    release(orderUuid, stockClient::release,
        orderCompensationCommandService::recordStockReleaseFailure);
  }

  // 보상 기록까지 실패해도 원래 오류를 가리지 않도록 로그만 남긴다.
  private static void release(UUID orderUuid, Consumer<UUID> release,
      Consumer<UUID> recordFailure) {
    try {
      release.accept(orderUuid);
    } catch (RuntimeException releaseError) {
      log.warn("예약 해제 실패, 보상 대상으로 기록합니다. orderUuid={}", orderUuid, releaseError);
      try {
        recordFailure.accept(orderUuid);
      } catch (RuntimeException recordError) {
        log.error("보상 기록 실패. orderUuid={}", orderUuid, recordError);
      }
    }
  }
}
