package com.teamon5.livepick.order.application.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.msa.common.core.error.BusinessException;
import com.msa.common.core.error.CommonErrorCode;
import com.teamon5.livepick.order.application.client.ShopAuthorizationClient;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ShopPermissionServiceImplTest {

  private static final UUID SHOP = UUID.randomUUID();
  private static final UUID ACCOUNT = UUID.randomUUID();

  private final ShopAuthorizationClient client = mock(ShopAuthorizationClient.class);
  private final ShopPermissionServiceImpl service = new ShopPermissionServiceImpl(client);

  @ParameterizedTest
  @ValueSource(strings = {"OWNER", "STAFF"})
  void 역할이_있으면_어떤_역할이든_허용한다(String role) {
    when(client.findShopRole(SHOP, ACCOUNT)).thenReturn(Optional.of(role));

    assertThatCode(() -> service.validateShopAdmin(ACCOUNT, SHOP)).doesNotThrowAnyException();
  }

  @Test
  void 역할이_없으면_403() {
    when(client.findShopRole(SHOP, ACCOUNT)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.validateShopAdmin(ACCOUNT, SHOP))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(CommonErrorCode.FORBIDDEN);
  }

  @Test
  void 로그인하지_않았으면_shop_service를_부르지_않고_401() {
    assertThatThrownBy(() -> service.validateShopAdmin(null, SHOP))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(CommonErrorCode.UNAUTHORIZED);

    verifyNoInteractions(client);
  }

  @Test
  void 권한_조회_실패는_그대로_전달한다() {
    when(client.findShopRole(SHOP, ACCOUNT))
        .thenThrow(new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR));

    assertThatThrownBy(() -> service.validateShopAdmin(ACCOUNT, SHOP))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
  }
}
