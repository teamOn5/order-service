package com.teamon5.livepick.order.infrastructure.client.user;

import com.teamon5.livepick.order.application.client.dto.AddressInfo;
import java.util.UUID;

// user-service InternalAddressResponse. 휴대폰 번호는 숫자만 온다.
public record AddressInternalResponse(String addressUuid, String addressAlias, String receiverName,
    String receiverPhone, String zipCode, String address, String addressDetail) {

  public AddressInfo toAddressInfo() {
    return new AddressInfo(UUID.fromString(addressUuid), addressAlias, receiverName,
        receiverPhone, zipCode, address, addressDetail);
  }
}
