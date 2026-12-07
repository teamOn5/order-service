package com.teamon5.livepick.order.presentation.dto;

import com.teamon5.livepick.order.application.dto.OrderCreateCommand;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand.ItemCommand;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand.ShopCommand;
import com.teamon5.livepick.order.domain.enums.OrderSource;
import com.teamon5.livepick.order.domain.enums.PurchaseChannel;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

// 가격·할인액은 받지 않는다. 금액은 서버가 상품·쇼핑몰·쿠폰 조회 결과로 계산한다.
public record OrderCreateRequest(
    @Schema(description = "주문 경로", example = "DIRECT") @NotNull OrderSource orderSource,
    @Schema(description = "배송지 ID, 없으면 기본 배송지") UUID addressId,
    @NotEmpty @Valid List<ShopRequest> shops) {

  public OrderCreateCommand toCommand() {
    return new OrderCreateCommand(orderSource, addressId,
        shops.stream().map(ShopRequest::toCommand).toList());
  }

  public record ShopRequest(
      @NotNull UUID shopId,
      @Schema(description = "이 쇼핑몰에 쓸 회원 쿠폰 ID, 없으면 쿠폰 미적용") UUID userCouponId,
      @Size(max = 255) String deliveryRequest,
      @NotEmpty @Valid List<ItemRequest> items) {

    ShopCommand toCommand() {
      return new ShopCommand(shopId, userCouponId, deliveryRequest,
          items.stream().map(ItemRequest::toCommand).toList());
    }
  }

  public record ItemRequest(
      @NotNull UUID productId,
      @Schema(description = "옵션 조합 ID, 옵션 없는 상품이면 없음") UUID optionCombinationId,
      @NotNull @Min(1) Integer quantity,
      @Schema(description = "장바구니 주문이면 필수") UUID cartItemId,
      @Schema(description = "구매 경로, 없으면 PRODUCT_PAGE") PurchaseChannel purchaseChannel,
      @Schema(description = "라이브·숏폼 ID (LIVE·SHORTFORM이면 필수)") UUID contentId,
      @Size(max = 100) String contentTitle) {

    ItemCommand toCommand() {
      PurchaseChannel channel =
          purchaseChannel == null ? PurchaseChannel.PRODUCT_PAGE : purchaseChannel;
      return new ItemCommand(productId, optionCombinationId, quantity, cartItemId,
          new PurchaseSource(channel, contentId, contentTitle));
    }
  }
}
