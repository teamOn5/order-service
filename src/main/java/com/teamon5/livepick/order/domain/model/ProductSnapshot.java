package com.teamon5.livepick.order.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;

public record ProductSnapshot(String name, String optionName, String summary, String imageUrl) {

  private static final int MAX_NAME_LENGTH = 200;
  private static final int MAX_SUMMARY_LENGTH = 255;
  private static final int MAX_IMAGE_URL_LENGTH = 1000;

  public ProductSnapshot {
    if (name == null || name.isBlank() || name.length() > MAX_NAME_LENGTH
        || exceeds(optionName, MAX_NAME_LENGTH)
        || exceeds(summary, MAX_SUMMARY_LENGTH)
        || exceeds(imageUrl, MAX_IMAGE_URL_LENGTH)) {
      throw new BusinessException(OrderErrorCode.INVALID_PRODUCT_SNAPSHOT);
    }
  }

  private static boolean exceeds(String value, int maxLength) {
    return value != null && value.length() > maxLength;
  }
}
