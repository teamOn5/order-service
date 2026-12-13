package com.teamon5.livepick.order.presentation.controller.docs;

// Swagger 예시 드롭다운 값. ID는 local 프로필 고정 데이터(LocalShopClient, LocalProductClient,
// LocalCouponClient)와 같아서 로컬에서 고르면 바로 성공·오류 응답을 확인할 수 있다.
final class OrderApiExamples {

  static final String ACCOUNT_ID_DESCRIPTION = "로그인 계정 ID. Gateway를 거치면 토큰의 계정으로 채워지고,"
      + " 서비스에 바로 호출할 때만 직접 넣는다. 로컬 고정 데이터는 예시에서 고른다.";

  static final String USER_ROLE_DESCRIPTION = "계정 역할. Gateway를 거치면 토큰의 역할로 채워지고,"
      + " 판매자 API는 SELLER·MANAGER만 통과한다(MEMBER는 403).";

  static final String ACCOUNT_ID = "11111111-1111-4111-8111-111111111111";
  static final String OTHER_ACCOUNT_ID = "99999999-9999-4999-8999-999999999999";
  static final String SHOP_ID = "22222222-2222-4222-8222-222222222222";

  static final String CREATE_DIRECT_WITH_COUPON = """
      {
        "orderSource": "DIRECT",
        "shops": [
          {
            "shopId": "22222222-2222-4222-8222-222222222222",
            "userCouponId": "cccccccc-0000-4000-8000-000000000002",
            "deliveryRequest": "문 앞에 놓아 주세요",
            "items": [
              {
                "productId": "aaaaaaaa-0000-4000-8000-000000000001",
                "optionCombinationId": "aaaaaaaa-0000-4000-8000-000000000011",
                "quantity": 1
              },
              { "productId": "aaaaaaaa-0000-4000-8000-000000000002", "quantity": 1 }
            ]
          }
        ]
      }
      """;

  static final String CREATE_DIRECT_NO_COUPON = """
      {
        "orderSource": "DIRECT",
        "shops": [
          {
            "shopId": "22222222-2222-4222-8222-222222222222",
            "items": [ { "productId": "aaaaaaaa-0000-4000-8000-000000000002", "quantity": 1 } ]
          }
        ]
      }
      """;

  static final String CREATE_LIVE = """
      {
        "orderSource": "DIRECT",
        "shops": [
          {
            "shopId": "22222222-2222-4222-8222-222222222222",
            "items": [
              {
                "productId": "aaaaaaaa-0000-4000-8000-000000000002",
                "quantity": 2,
                "purchaseChannel": "LIVE",
                "contentId": "dddddddd-1111-4111-8111-111111111111",
                "contentTitle": "머그 라이브"
              }
            ]
          }
        ]
      }
      """;

  static final String CREATE_COUPON_MIN_AMOUNT = """
      {
        "orderSource": "DIRECT",
        "shops": [
          {
            "shopId": "22222222-2222-4222-8222-222222222222",
            "userCouponId": "cccccccc-0000-4000-8000-000000000001",
            "items": [ { "productId": "aaaaaaaa-0000-4000-8000-000000000002", "quantity": 1 } ]
          }
        ]
      }
      """;

  static final String CREATE_SOLD_OUT = """
      {
        "orderSource": "DIRECT",
        "shops": [
          {
            "shopId": "22222222-2222-4222-8222-222222222222",
            "items": [ { "productId": "aaaaaaaa-0000-4000-8000-000000000003", "quantity": 1 } ]
          }
        ]
      }
      """;

  static final String CREATE_CLOSED_SHOP = """
      {
        "orderSource": "DIRECT",
        "shops": [
          {
            "shopId": "33333333-3333-4333-8333-333333333333",
            "items": [ { "productId": "aaaaaaaa-0000-4000-8000-000000000002", "quantity": 1 } ]
          }
        ]
      }
      """;

  static final String CREATE_OUT_OF_STOCK = """
      {
        "orderSource": "DIRECT",
        "shops": [
          {
            "shopId": "22222222-2222-4222-8222-222222222222",
            "items": [
              {
                "productId": "aaaaaaaa-0000-4000-8000-000000000001",
                "optionCombinationId": "aaaaaaaa-0000-4000-8000-000000000011",
                "quantity": 11
              }
            ]
          }
        ]
      }
      """;

  static final String RETURN_SELLER_FAULT = """
      {
        "orderShopId": "33333333-3333-4333-8333-333333333333",
        "reasonCode": "DEFECT_SELLER",
        "reasonDetail": "포장을 열어 보니 상품이 깨져 있어요.",
        "pickupMethod": "COURIER_PICKUP",
        "driverMessage": "문 앞에 두었어요."
      }
      """;

  static final String RETURN_CHANGE_OF_MIND = """
      {
        "orderShopId": "33333333-3333-4333-8333-333333333333",
        "reasonCode": "CHANGE_OF_MIND",
        "pickupMethod": "SELF_SEND"
      }
      """;

  static final String CANCEL_WITH_REASON = """
      { "reasonDetail": "단순 변심" }
      """;

  static final String CANCEL_EMPTY = "{}";

  static final String SELLER_CANCEL = """
      { "reasonDetail": "재고 소진으로 발송이 어렵습니다." }
      """;

  static final String DELIVERY_SHIP = """
      {
        "deliveryStatus": "IN_DELIVERY",
        "courierCompany": "CJ",
        "trackingNumber": "123456789012"
      }
      """;

  static final String DELIVERY_DONE = """
      { "deliveryStatus": "DELIVERED" }
      """;

  static final String DELIVERY_SHIP_NO_TRACKING = """
      { "deliveryStatus": "IN_DELIVERY", "courierCompany": "CJ" }
      """;

  private OrderApiExamples() {
  }
}
