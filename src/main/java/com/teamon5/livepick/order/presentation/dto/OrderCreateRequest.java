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
    @Schema(description = "주문 경로. CART 장바구니, DIRECT 바로구매", example = "DIRECT")
    @NotNull OrderSource orderSource,
    @Schema(description = "배송지 ID, 없으면 기본 배송지") UUID addressId,
    @Schema(description = "쇼핑몰별 주문 묶음 (1개 이상)") @NotEmpty @Valid List<ShopRequest> shops) {

  public OrderCreateCommand toCommand() {
    return new OrderCreateCommand(orderSource, addressId,
        shops.stream().map(ShopRequest::toCommand).toList());
  }

  public record ShopRequest(
      @Schema(description = "쇼핑몰 ID") @NotNull UUID shopId,
      @Schema(description = "이 쇼핑몰에 쓸 회원 쿠폰 ID, 없으면 쿠폰 미적용") UUID userCouponId,
      @Schema(description = "배송 요청사항 (선택, 최대 255자)", example = "문 앞에 놓아 주세요")
      @Size(max = 255) String deliveryRequest,
      @Schema(description = "이 쇼핑몰에서 주문할 상품 (1개 이상, 같은 상품·옵션 중복 불가)")
      @NotEmpty @Valid List<ItemRequest> items) {

    ShopCommand toCommand() {
      return new ShopCommand(shopId, userCouponId, deliveryRequest,
          items.stream().map(ItemRequest::toCommand).toList());
    }
  }

  public record ItemRequest(
      @Schema(description = "상품 ID") @NotNull UUID productId,
      @Schema(description = "옵션 조합 ID, 옵션 없는 상품이면 없음") UUID optionCombinationId,
      @Schema(description = "수량 (1 이상)", example = "1") @NotNull @Min(1) Integer quantity,
      @Schema(description = "장바구니 주문이면 필수") UUID cartItemId,
      @Schema(description = "구매 경로. PRODUCT_PAGE 상품 페이지(기본), LIVE 라이브, SHORTFORM 숏폼")
      PurchaseChannel purchaseChannel,
      @Schema(description = "라이브·숏폼 ID (LIVE·SHORTFORM이면 필수)") UUID contentId,
      @Schema(description = "라이브·숏폼 제목 (선택, 최대 100자)") @Size(max = 100) String contentTitle) {

    ItemCommand toCommand() {
      PurchaseChannel channel =
          purchaseChannel == null ? PurchaseChannel.PRODUCT_PAGE : purchaseChannel;
      return new ItemCommand(productId, optionCombinationId, quantity, cartItemId,
          new PurchaseSource(channel, contentId, contentTitle));
    }
  }
}
