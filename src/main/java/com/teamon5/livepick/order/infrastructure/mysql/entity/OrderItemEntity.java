package com.teamon5.livepick.order.infrastructure.mysql.entity;

import com.teamon5.livepick.order.domain.enums.OrderItemStatus;
import com.teamon5.livepick.order.domain.enums.PurchaseChannel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "order_items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderItemEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "order_item_uuid", nullable = false, unique = true, length = 36,
      updatable = false)
  private UUID orderItemUuid;

  @Column(name = "order_shop_id", nullable = false, updatable = false)
  private Long orderShopId;

  @Column(name = "product_uuid", nullable = false, length = 36, updatable = false)
  private UUID productUuid;

  @Column(name = "option_combination_uuid", length = 36, updatable = false)
  private UUID optionCombinationUuid;

  @Column(name = "cart_item_uuid", length = 36, updatable = false)
  private UUID cartItemUuid;

  @Enumerated(EnumType.STRING)
  @Column(name = "purchase_channel", nullable = false, length = 20, updatable = false)
  private PurchaseChannel purchaseChannel;

  @Column(name = "source_content_uuid", length = 36, updatable = false)
  private UUID sourceContentUuid;

  @Column(name = "source_content_title", length = 100, updatable = false)
  private String sourceContentTitle;

  @Column(name = "product_name", nullable = false, length = 200, updatable = false)
  private String productName;

  @Column(name = "option_name", length = 200, updatable = false)
  private String optionName;

  @Column(name = "product_summary", updatable = false)
  private String productSummary;

  @Column(name = "image_url", length = 1000, updatable = false)
  private String imageUrl;

  @Column(name = "regular_unit_price", nullable = false, updatable = false)
  private long regularUnitPrice;

  @Column(name = "sale_unit_price", nullable = false, updatable = false)
  private long saleUnitPrice;

  @Column(name = "quantity", nullable = false, updatable = false)
  private int quantity;

  @Column(name = "line_amount", nullable = false, updatable = false)
  private long lineAmount;

  @Column(name = "coupon_discount_amount", nullable = false)
  private long couponDiscountAmount;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 30)
  private OrderItemStatus status;

  public OrderItemEntity(Long id, UUID orderItemUuid, Long orderShopId, UUID productUuid,
      UUID optionCombinationUuid, UUID cartItemUuid, PurchaseChannel purchaseChannel,
      UUID sourceContentUuid, String sourceContentTitle, String productName, String optionName,
      String productSummary, String imageUrl, long regularUnitPrice, long saleUnitPrice,
      int quantity, long lineAmount, long couponDiscountAmount, OrderItemStatus status) {
    this.id = id;
    this.orderItemUuid = orderItemUuid;
    this.orderShopId = orderShopId;
    this.productUuid = productUuid;
    this.optionCombinationUuid = optionCombinationUuid;
    this.cartItemUuid = cartItemUuid;
    this.purchaseChannel = purchaseChannel;
    this.sourceContentUuid = sourceContentUuid;
    this.sourceContentTitle = sourceContentTitle;
    this.productName = productName;
    this.optionName = optionName;
    this.productSummary = productSummary;
    this.imageUrl = imageUrl;
    this.regularUnitPrice = regularUnitPrice;
    this.saleUnitPrice = saleUnitPrice;
    this.quantity = quantity;
    this.lineAmount = lineAmount;
    this.couponDiscountAmount = couponDiscountAmount;
    this.status = status;
  }
}
