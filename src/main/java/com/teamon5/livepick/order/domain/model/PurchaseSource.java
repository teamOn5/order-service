package com.teamon5.livepick.order.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.PurchaseChannel;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.util.UUID;

public record PurchaseSource(PurchaseChannel channel, UUID contentUuid, String contentTitle) {

  private static final int MAX_CONTENT_TITLE_LENGTH = 100;

  public PurchaseSource {
    if (!isValid(channel, contentUuid, contentTitle)) {
      throw new BusinessException(OrderErrorCode.INVALID_PURCHASE_SOURCE);
    }
  }

  public static PurchaseSource productPage() {
    return new PurchaseSource(PurchaseChannel.PRODUCT_PAGE, null, null);
  }

  private static boolean isValid(PurchaseChannel channel, UUID contentUuid, String contentTitle) {
    if (channel == null || !isValidTitle(contentTitle)) {
      return false;
    }
    if (channel.requiresContent()) {
      return contentUuid != null;
    }
    return contentUuid == null && contentTitle == null;
  }

  private static boolean isValidTitle(String contentTitle) {
    return contentTitle == null
        || (!contentTitle.isBlank() && contentTitle.length() <= MAX_CONTENT_TITLE_LENGTH);
  }
}
