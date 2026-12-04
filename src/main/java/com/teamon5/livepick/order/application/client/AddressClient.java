package com.teamon5.livepick.order.application.client;

import com.teamon5.livepick.order.application.client.dto.AddressInfo;
import java.util.Optional;
import java.util.UUID;

public interface AddressClient {

  // 다른 회원의 배송지는 없는 배송지와 같이 비어 있다.
  Optional<AddressInfo> findAddress(UUID accountUuid, UUID addressUuid);

  Optional<AddressInfo> findDefaultAddress(UUID accountUuid);
}
