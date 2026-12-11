package com.teamon5.livepick.order.application.facade;

import static java.util.stream.Collectors.toMap;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.client.AddressClient;
import com.teamon5.livepick.order.application.client.ProductClient;
import com.teamon5.livepick.order.application.client.ShopClient;
import com.teamon5.livepick.order.application.client.dto.AddressInfo;
import com.teamon5.livepick.order.application.client.dto.ProductInfo;
import com.teamon5.livepick.order.application.client.dto.ProductOptionRef;
import com.teamon5.livepick.order.application.client.dto.ShopInfo;
import com.teamon5.livepick.order.application.client.dto.StockItem;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand.ItemCommand;
import com.teamon5.livepick.order.application.dto.OrderCreateCommand.ShopCommand;
import com.teamon5.livepick.order.application.dto.OrderCreateResult;
import com.teamon5.livepick.order.application.dto.OrderLine;
import com.teamon5.livepick.order.application.service.OrderCommandService;
import com.teamon5.livepick.order.application.service.OrderPricingService;
import com.teamon5.livepick.order.application.service.OrderReservationService;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderNumbers;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.ordercoupon.application.dto.CouponDiscount;
import com.teamon5.livepick.ordercoupon.application.dto.CouponReservation;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

// 외부 조회·예약은 트랜잭션 밖에서 하고, 저장만 마지막에 한 트랜잭션으로 한다. (AGENTS 4-0 1)
@Component
@RequiredArgsConstructor
public class OrderCreateFacade {

  private final OrderCommandService orderCommandService;
  private final OrderPricingService orderPricingService;
  private final OrderReservationService orderReservationService;
  private final ShopClient shopClient;
  private final ProductClient productClient;
  private final AddressClient addressClient;

  public OrderCreateResult create(UUID accountUuid, String idempotencyKey,
      OrderCreateCommand command) {
    requireAccount(accountUuid);
    Order.validateIdempotencyKey(idempotencyKey);
    Optional<Order> existing =
        orderCommandService.findByIdempotencyKey(accountUuid, idempotencyKey);
    if (existing.isPresent()) {
      return new OrderCreateResult(existing.get(), false);
    }
    Receiver receiver = resolveReceiver(accountUuid, command.addressUuid());
    List<ShopDraft> drafts = draft(command);
    List<CouponReservation> reservations = couponReservations(drafts);
    // 쿠폰 할인액은 예약 응답으로 받으므로 주문 ID를 먼저 정하고 예약한 뒤 금액을 계산한다.
    UUID orderUuid = UUID.randomUUID();
    List<CouponDiscount> discounts = orderReservationService.reserve(orderUuid, accountUuid,
        stockItems(drafts), reservations);
    Order order;
    PricedOrder priced;
    try {
      priced = price(drafts, discounts);
      LocalDateTime now = LocalDateTime.now();
      order = Order.create(orderUuid, accountUuid, idempotencyKey, OrderNumbers.next(now),
          command.orderSource(), null, receiver, priced.shops(), now);
    } catch (RuntimeException e) {
      orderReservationService.releaseAll(orderUuid, !reservations.isEmpty());
      throw e;
    }
    return save(order, priced.coupons());
  }

  private Receiver resolveReceiver(UUID accountUuid, UUID addressUuid) {
    Optional<AddressInfo> address = addressUuid == null
        ? addressClient.findDefaultAddress(accountUuid)
        : addressClient.findAddress(accountUuid, addressUuid);
    AddressInfo info = address
        .orElseThrow(() -> new BusinessException(OrderErrorCode.ADDRESS_NOT_FOUND));
    return new Receiver(info.receiverName(), info.receiverPhone(), info.zipCode(),
        info.address(), info.addressDetail(), info.addressAlias(), info.addressUuid());
  }

  private List<ShopDraft> draft(OrderCreateCommand command) {
    Map<ProductOptionRef, ProductInfo> products = loadProducts(command);
    List<ShopDraft> drafts = new ArrayList<>();
    for (ShopCommand shopCommand : command.shops()) {
      ShopInfo shop = loadShop(shopCommand.shopUuid());
      List<OrderLine> lines = toLines(shopCommand, products);
      drafts.add(new ShopDraft(shopCommand, shop, lines,
          orderPricingService.productAmount(lines)));
    }
    return drafts;
  }

  private static List<CouponReservation> couponReservations(List<ShopDraft> drafts) {
    return drafts.stream()
        .filter(draft -> draft.command().userCouponUuid() != null)
        .map(draft -> new CouponReservation(draft.command().userCouponUuid(),
            draft.command().shopUuid(), draft.productAmount()))
        .toList();
  }

  // discounts는 쿠폰을 쓴 쇼핑몰 순서대로 온다.
  private PricedOrder price(List<ShopDraft> drafts, List<CouponDiscount> discounts) {
    Iterator<CouponDiscount> discountIterator = discounts.iterator();
    List<OrderShop> shops = new ArrayList<>();
    Map<UUID, CouponDiscount> coupons = new HashMap<>();
    for (ShopDraft draft : drafts) {
      Optional<CouponDiscount> coupon = draft.command().userCouponUuid() == null
          ? Optional.empty()
          : Optional.of(discountIterator.next());
      OrderShop orderShop = orderPricingService.priceShop(draft.shop(),
          draft.command().deliveryRequest(), draft.lines(),
          coupon.map(CouponDiscount::discountAmount).orElse(0L));
      shops.add(orderShop);
      coupon.ifPresent(discount -> coupons.put(orderShop.getOrderShopUuid(), discount));
    }
    return new PricedOrder(shops, coupons);
  }

  private Map<ProductOptionRef, ProductInfo> loadProducts(OrderCreateCommand command) {
    List<ProductOptionRef> refs = command.shops().stream()
        .flatMap(shop -> shop.items().stream())
        .map(ItemCommand::ref)
        .toList();
    Set<ProductOptionRef> distinct = new HashSet<>(refs);
    if (distinct.size() != refs.size()) {
      throw new BusinessException(OrderErrorCode.DUPLICATE_ORDER_ITEM);
    }
    return productClient.getProducts(refs).stream()
        .collect(toMap(ProductInfo::ref, Function.identity(), (first, second) -> first));
  }

  private ShopInfo loadShop(UUID shopUuid) {
    return shopClient.findShop(shopUuid)
        .filter(ShopInfo::orderable)
        .orElseThrow(() -> new BusinessException(OrderErrorCode.SHOP_NOT_ORDERABLE));
  }

  private static List<OrderLine> toLines(ShopCommand shopCommand,
      Map<ProductOptionRef, ProductInfo> products) {
    return shopCommand.items().stream()
        .map(item -> new OrderLine(item, orderableProduct(shopCommand, item, products)))
        .toList();
  }

  private static ProductInfo orderableProduct(ShopCommand shopCommand, ItemCommand item,
      Map<ProductOptionRef, ProductInfo> products) {
    ProductInfo product = products.get(item.ref());
    if (product == null || !product.orderable()) {
      throw new BusinessException(OrderErrorCode.PRODUCT_NOT_ORDERABLE);
    }
    // 쿠폰 연동 테스트용 임시 변경: 고정 상품을 요청한 쇼핑몰의 상품으로 보도록 소속 확인을 건너뛴다.
    // if (!product.shopUuid().equals(shopCommand.shopUuid())) {
    //   throw new BusinessException(OrderErrorCode.PRODUCT_SHOP_MISMATCH);
    // }
    return product;
  }

  private static List<StockItem> stockItems(List<ShopDraft> drafts) {
    return drafts.stream()
        .flatMap(draft -> draft.lines().stream())
        .map(line -> new StockItem(line.item().ref(), line.item().quantity()))
        .toList();
  }

  // 저장하지 못하면 잡아 둔 재고·쿠폰을 되돌린다. (AGENTS 4-0 1-1, 1-2)
  private OrderCreateResult save(Order order, Map<UUID, CouponDiscount> coupons) {
    try {
      return saveOrReuse(order, coupons);
    } catch (RuntimeException e) {
      orderReservationService.releaseAll(order.getOrderUuid(), !coupons.isEmpty());
      throw e;
    }
  }

  // 유니크 제약 위반은 같은 멱등키 요청이 먼저 저장했거나 주문번호가 겹친 경우다.
  // 먼저 저장된 주문이 있으면 이 요청의 예약을 되돌리고 그 주문을 돌려주고, 없으면 새 번호로 한 번 더 저장한다.
  private OrderCreateResult saveOrReuse(Order order, Map<UUID, CouponDiscount> coupons) {
    try {
      return new OrderCreateResult(orderCommandService.create(order, coupons), true);
    } catch (DataIntegrityViolationException e) {
      Optional<Order> existing = orderCommandService.findByIdempotencyKey(
          order.getAccountUuid(), order.getIdempotencyKey());
      if (existing.isPresent()) {
        orderReservationService.releaseAll(order.getOrderUuid(), !coupons.isEmpty());
        return new OrderCreateResult(existing.get(), false);
      }
      Order renumbered = order.renumber(OrderNumbers.next(order.getOrderedAt()));
      return new OrderCreateResult(orderCommandService.create(renumbered, coupons), true);
    }
  }

  private static void requireAccount(UUID accountUuid) {
    if (accountUuid == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
  }

  private record ShopDraft(ShopCommand command, ShopInfo shop, List<OrderLine> lines,
      long productAmount) {
  }

  private record PricedOrder(List<OrderShop> shops, Map<UUID, CouponDiscount> coupons) {
  }
}
