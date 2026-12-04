package com.teamon5.livepick.order.application.dto;

import com.teamon5.livepick.order.application.client.dto.ProductOptionRef;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import java.util.List;
import java.util.UUID;

// 가격·할인액은 받지 않는다. 금액은 서버가 상품·쇼핑몰·쿠폰 조회 결과로 계산한다.
// addressUuid가 null이면 기본 배송지를 쓴다.
public record OrderCreateCommand(OrderSource orderSource, UUID addressUuid,
    List<ShopCommand> shops) {

  // userCouponUuid가 null이면 이 쇼핑몰에는 쿠폰을 쓰지 않는다.
  public record ShopCommand(UUID shopUuid, UUID userCouponUuid, String deliveryRequest,
      List<ItemCommand> items) {
  }

  public record ItemCommand(UUID productUuid, UUID optionCombinationUuid, int quantity,
      UUID cartItemUuid, PurchaseSource purchaseSource) {

    public ProductOptionRef ref() {
      return new ProductOptionRef(productUuid, optionCombinationUuid);
    }
  }
}
