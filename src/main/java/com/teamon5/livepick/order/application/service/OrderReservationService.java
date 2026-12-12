package com.teamon5.livepick.order.application.service;

import com.teamon5.livepick.order.application.client.dto.StockItem;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import java.util.List;
import java.util.UUID;

// 외부 호출만 하므로 트랜잭션 밖에서 호출한다.
public interface OrderReservationService {

  // 재고 → 쿠폰 순으로 잡고, 쿠폰마다 예약 결과(할인액 포함)를 coupons 순서대로 돌려준다.
  // 쿠폰을 못 잡으면 잡은 재고를 되돌리고 쿠폰 오류를 그대로 던진다.
  // 쿠폰이 여러 장이면 일부만 잡혔을 수 있어 쿠폰도 되돌린다.
  // coupons가 비어 있으면 쿠폰은 호출하지 않고 빈 목록을 돌려준다.
  List<CouponDiscount> reserve(UUID orderUuid, UUID accountUuid, List<StockItem> stockItems,
      List<CouponReservation> coupons);

  // 잡은 재고와 쿠폰을 모두 되돌린다. 되돌리기에 실패하면 보상 대상으로 기록하고 예외를 던지지 않는다.
  void releaseAll(UUID orderUuid, boolean couponsReserved);

  // 보상 재시도용이다. 재고만 해제하고, 실패하면 보상 기록 없이 예외를 그대로 던진다.
  void releaseStock(UUID orderUuid);
}
