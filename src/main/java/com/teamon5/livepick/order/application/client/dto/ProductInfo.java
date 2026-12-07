package com.teamon5.livepick.order.application.client.dto;

import java.util.UUID;

public record ProductInfo(UUID productUuid, UUID optionCombinationUuid, UUID shopUuid,
    String productName, String optionName, String summary, String imageUrl,
    long regularPrice, long salePrice, boolean orderable) {

  public ProductOptionRef ref() {
    return new ProductOptionRef(productUuid, optionCombinationUuid);
  }
}
