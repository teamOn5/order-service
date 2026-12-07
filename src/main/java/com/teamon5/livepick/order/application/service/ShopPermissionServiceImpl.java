package com.teamon5.livepick.order.application.service;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.client.ShopAuthorizationClient;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// 외부 호출이므로 트랜잭션을 열지 않는다. 호출하는 쪽도 트랜잭션 밖에서 부른다.
@Service
@RequiredArgsConstructor
public class ShopPermissionServiceImpl implements ShopPermissionService {

  private final ShopAuthorizationClient shopAuthorizationClient;

  // 역할 이름과 관계없이 쇼핑몰 관리자이면 허용한다.
  @Override
  public void validateShopAdmin(UUID accountUuid, UUID shopUuid) {
    if (accountUuid == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
    if (shopAuthorizationClient.findShopRole(shopUuid, accountUuid).isEmpty()) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN);
    }
  }
}
