package com.teamon5.livepick.order.infrastructure.client.local;

import com.teamon5.livepick.order.application.client.AddressClient;
import com.teamon5.livepick.order.application.client.dto.AddressInfo;
import java.util.Optional;
import java.util.UUID;
// import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

// user-service 배송지 내부 API(US-1)가 생기기 전까지 로컬에서 쓰는 고정 배송지다.
// 어떤 회원이든 같은 기본 배송지 하나를 가진 것으로 본다.
// 쿠폰 연동 테스트용 임시 변경: product-service·user-service 내부 API가 생기기 전까지 local 외 프로필에서도 고정값을 쓴다.
@Component
// @Profile("local")
public class LocalAddressClient implements AddressClient {

  public static final UUID HOME = UUID.fromString("bbbbbbbb-0000-4000-8000-000000000001");

  private static final AddressInfo HOME_ADDRESS = new AddressInfo(HOME, "집", "홍길동",
      "010-1234-5678", "06236", "서울특별시 강남구 테헤란로 1", "101호");

  @Override
  public Optional<AddressInfo> findAddress(UUID accountUuid, UUID addressUuid) {
    return HOME.equals(addressUuid) ? Optional.of(HOME_ADDRESS) : Optional.empty();
  }

  @Override
  public Optional<AddressInfo> findDefaultAddress(UUID accountUuid) {
    return Optional.of(HOME_ADDRESS);
  }
}
