package com.teamon5.livepick.order.infrastructure.mysql.mapper;

import static java.util.stream.Collectors.groupingBy;

import com.teamon5.livepick.order.domain.model.Order;
import com.teamon5.livepick.order.domain.model.OrderItem;
import com.teamon5.livepick.order.domain.model.OrderShop;
import com.teamon5.livepick.order.domain.model.ProductSnapshot;
import com.teamon5.livepick.order.domain.model.PurchaseSource;
import com.teamon5.livepick.order.domain.model.Receiver;
import com.teamon5.livepick.order.domain.model.SellerOrder;
import com.teamon5.livepick.order.domain.model.Shipment;
import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderEntity;
import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderItemEntity;
import com.teamon5.livepick.order.infrastructure.mysql.entity.OrderShopEntity;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class OrderEntityMapper {

  private OrderEntityMapper() {
  }

  public static OrderEntity toEntity(Order order) {
    Receiver receiver = order.getReceiver();
    return new OrderEntity(order.getId(), order.getOrderUuid(), order.getOrderNumber(),
        order.getAccountUuid(), order.getIdempotencyKey(), order.getOrderSource(),
        order.getStatus(), order.getStatusBeforeCancel(), order.getCancelRequestUuid(),
        order.getCancelReason(), order.getTotalRegularAmount(), order.getTotalProductAmount(),
        order.getTotalDiscountAmount(), order.getTotalDeliveryFee(),
        order.getFinalPaymentAmount(), order.getTotalRefundedAmount(), order.getOrdererName(),
        receiver.name(), receiver.phone(), receiver.zipCode(), receiver.address(),
        receiver.addressDetail(), receiver.addressAlias(), receiver.sourceAddressUuid(),
        order.getOrderedAt(), order.getPaidAt(), order.getCanceledAt(), order.getCompletedAt(),
        order.getVersion());
  }

  public static OrderShopEntity toEntity(OrderShop shop, Long orderId, LocalDateTime orderedAt) {
    Shipment shipment = shop.getShipment();
    return new OrderShopEntity(shop.getId(), shop.getOrderShopUuid(), orderId,
        shop.getShopUuid(), shop.getShopName(), shop.getShopImageUrl(), shop.getRegularAmount(),
        shop.getProductAmount(), shop.getDiscountAmount(), shop.getDeliveryFee(),
        shop.getPaymentAmount(), shop.getDeliveryPolicySnapshot(), shop.getDeliveryRequest(),
        shop.getDeliveryStatus(), shipment.courierCompany(), shipment.trackingNumber(),
        shipment.shippedAt(), shipment.deliveredAt(), orderedAt);
  }

  public static OrderItemEntity toEntity(OrderItem item, Long orderShopId) {
    PurchaseSource source = item.getPurchaseSource();
    ProductSnapshot product = item.getProduct();
    return new OrderItemEntity(item.getId(), item.getOrderItemUuid(), orderShopId,
        item.getProductUuid(), item.getOptionCombinationUuid(), item.getCartItemUuid(),
        source.channel(), source.contentUuid(), source.contentTitle(), product.name(),
        product.optionName(), product.summary(), product.imageUrl(), item.getRegularUnitPrice(),
        item.getSaleUnitPrice(), item.getQuantity(), item.getLineAmount(),
        item.getCouponDiscountAmount(), item.getStatus());
  }

  public static Order toDomain(OrderEntity entity, List<OrderShopEntity> shops,
      List<OrderItemEntity> items) {
    Map<Long, List<OrderItemEntity>> itemsByShop =
        items.stream().collect(groupingBy(OrderItemEntity::getOrderShopId));
    return Order.restore(entity.getId(), entity.getOrderUuid(), entity.getOrderNumber(),
        entity.getAccountUuid(), entity.getIdempotencyKey(), entity.getOrderSource(),
        entity.getStatus(), entity.getStatusBeforeCancel(), entity.getCancelRequestUuid(),
        entity.getCancelReason(), entity.getTotalRefundedAmount(), entity.getOrdererName(),
        toReceiver(entity),
        shops.stream()
            .map(shop -> toDomain(shop, itemsByShop.getOrDefault(shop.getId(), List.of())))
            .toList(),
        entity.getOrderedAt(), entity.getPaidAt(), entity.getCanceledAt(),
        entity.getCompletedAt(), entity.getVersion());
  }

  public static SellerOrder toSellerOrder(OrderEntity order, OrderShopEntity shop,
      List<OrderItemEntity> items) {
    return new SellerOrder(order.getOrderUuid(), order.getOrderNumber(), order.getStatus(),
        toReceiver(order), order.getOrderedAt(), order.getPaidAt(), toDomain(shop, items));
  }

  private static Receiver toReceiver(OrderEntity entity) {
    return new Receiver(entity.getReceiverName(), entity.getReceiverPhone(),
        entity.getZipCode(), entity.getAddress(), entity.getAddressDetail(),
        entity.getAddressAlias(), entity.getSourceAddressUuid());
  }

  private static OrderShop toDomain(OrderShopEntity entity, List<OrderItemEntity> items) {
    return OrderShop.restore(entity.getId(), entity.getOrderShopUuid(), entity.getShopUuid(),
        entity.getShopName(), entity.getShopImageUrl(), entity.getDeliveryFee(),
        entity.getDeliveryPolicySnapshot(), entity.getDeliveryRequest(),
        entity.getDeliveryStatus(), new Shipment(entity.getCourierCompany(),
            entity.getTrackingNumber(), entity.getShippedAt(), entity.getDeliveredAt()),
        items.stream().map(OrderEntityMapper::toDomain).toList());
  }

  private static OrderItem toDomain(OrderItemEntity entity) {
    return OrderItem.restore(entity.getId(), entity.getOrderItemUuid(), entity.getProductUuid(),
        entity.getOptionCombinationUuid(), entity.getCartItemUuid(),
        new PurchaseSource(entity.getPurchaseChannel(), entity.getSourceContentUuid(),
            entity.getSourceContentTitle()),
        new ProductSnapshot(entity.getProductName(), entity.getOptionName(),
            entity.getProductSummary(), entity.getImageUrl()),
        entity.getRegularUnitPrice(), entity.getSaleUnitPrice(), entity.getQuantity(),
        entity.getCouponDiscountAmount(), entity.getStatus());
  }
}
