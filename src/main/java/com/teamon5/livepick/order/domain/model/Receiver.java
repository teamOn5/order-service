package com.teamon5.livepick.order.domain.model;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.util.UUID;

public record Receiver(String name, String phone, String zipCode, String address,
    String addressDetail, String addressAlias, UUID sourceAddressUuid) {

  private static final int MAX_NAME_LENGTH = 50;
  private static final int MAX_PHONE_LENGTH = 20;
  private static final int MAX_ZIP_CODE_LENGTH = 10;
  private static final int MAX_ADDRESS_LENGTH = 255;
  private static final int MAX_ALIAS_LENGTH = 20;

  public Receiver {
    if (!isRequired(name, MAX_NAME_LENGTH)
        || !isRequired(phone, MAX_PHONE_LENGTH)
        || !isRequired(zipCode, MAX_ZIP_CODE_LENGTH)
        || !isRequired(address, MAX_ADDRESS_LENGTH)
        || exceeds(addressDetail, MAX_ADDRESS_LENGTH)
        || exceeds(addressAlias, MAX_ALIAS_LENGTH)) {
      throw new BusinessException(OrderErrorCode.INVALID_ORDERER_INFO);
    }
  }

  private static boolean isRequired(String value, int maxLength) {
    return value != null && !value.isBlank() && value.length() <= maxLength;
  }

  private static boolean exceeds(String value, int maxLength) {
    return value != null && value.length() > maxLength;
  }
}
