# REST API 명세

상태: 사전 개발 기준. 경로/필드는 구현 중 API Issue #2 및 접근 가능한 ERD 확인 후 조정합니다. 모든 응답은 공통 `ApiResponse<T>` 래퍼를 사용합니다. UUID는 예시 값입니다.

## 공통 응답

```json
{"success":true,"data":{},"error":null}
```

오류는 `{"success":false,"data":null,"error":{"code":"ORDER4000","message":"요청을 처리할 수 없습니다."}}` 형태입니다. 오류 enum 상수는 `UPPER_SNAKE_CASE`, `code()`는 `^[A-Z]+\d{4}$` 규칙을 따릅니다.

## Buyer Order API

| Method / Path | 설명 |
|---|---|
| POST `/api/v1/orders` | 주문 생성, 재고/쿠폰 동기 예약 |
| GET `/api/v1/orders` | 내 주문 목록, 커서 기반 조회 |
| GET `/api/v1/orders/{orderUuid}` | 주문 상세 |
| POST `/api/v1/orders/{orderUuid}/cancel` | 취소 요청; 상태에 따라 즉시 취소 또는 승인 절차 |

주문 생성 요청 예시(주소 UUID와 인라인 배송지가 함께 오면 UUID 우선):

```json
{
  "purchaseType":"CART",
  "addressUuid":"addr-uuid",
  "shippingAddress":null,
  "items":[{"productUuid":"product-uuid","quantity":2}],
  "couponUuid":"coupon-uuid"
}
```

`addressUuid`와 `shippingAddress`가 모두 생략되면 `GET /api/v1/internal/users/{userUuid}/addresses/default`를 호출합니다. 기본 주소가 없으면 HTTP 400 `ORDER4000`입니다. 배송지 스냅샷은 주문 레코드에 보존합니다. `CART`와 바로 구매 유형을 구분하며 바로 구매 항목은 장바구니에 기록하지 않습니다.

```json
{"success":true,"data":{"orderUuid":"order-uuid","orderStatus":"CREATED","totalAmount":24000,"totalDeliveryFee":3000,"paymentDeadline":"2026-12-02T12:15:00Z"},"error":null}
```

한 shop의 묶음 배송비는 해당 shop 첫 order item에만 할당하고 나머지 항목은 0으로 합니다. 따라서 주문 배송비 합계는 항목 배송비 합계와 같습니다.

## Payment API

| Method / Path | 설명 |
|---|---|
| POST `/api/v1/payments/ready` | 주문 결제 준비, Toss 결제용 정보 반환 |
| POST `/api/v1/payments/confirm` | PG 승인 검증 및 결제 승인 |
| POST `/api/v1/payments/fail` | PG 실패를 확인하고 즉시 주문 취소 |
| GET `/api/v1/payments/{paymentUuid}` | 결제 상태 조회 |

```json
POST /api/v1/payments/fail
{"orderUuid":"order-uuid","paymentKey":"pg-key","reason":"DECLINED"}
```

요청자는 주문/결제 소유자로 인증되어야 하며 서버에서 Toss 상태를 검증하거나 서명된 PG 웹훅으로 확인해야 합니다. 성공 처리 시 Payment와 PaymentTransaction을 `FAILED`로 기록하고 Order와 OrderItem을 즉시 `CANCELED`로 전이한 뒤 `order.canceled` Outbox를 기록해 재고/쿠폰 예약을 해제합니다. 클라이언트는 검증 전 재호출하거나 다른 주문 생성으로 우회하지 말고 결과 조회/PG 확인 후 응답을 기다립니다. 중복 요청은 멱등하게 처리합니다.

`READY` 및 예약 TTL은 15분입니다. 미승인 주문은 만료 시 자동 취소되고 예약이 해제됩니다. PG 결과가 `UNKNOWN`이면 Payment는 `PROCESSING`, PaymentTransaction은 `UNKNOWN`으로 유지하며 reconciliation 완료 전 취소/자원 해제를 하지 않습니다.

## Seller Order / Delivery API

| Method / Path | 설명 |
|---|---|
| GET `/api/v1/seller/orders` | 판매자 소유 주문 목록 |
| GET `/api/v1/seller/orders/{orderUuid}` | 판매자 주문 상세 |
| POST `/api/v1/seller/orders/{orderUuid}/confirm` | 주문 처리 승인 |
| POST `/api/v1/seller/orders/{orderUuid}/items/{orderItemUuid}/cancel/approve` | 항목 취소 승인 |
| POST `/api/v1/seller/orders/{orderUuid}/delivery` | 배송 정보/송장 등록 |
| POST `/api/v1/seller/orders/{orderUuid}/delivery/complete` | 배송 완료 처리 |
| POST `/api/v1/seller/orders/{orderUuid}/return/approve` | 반품 요청 승인 |
| POST `/api/v1/seller/orders/{orderUuid}/return/confirm` | 반품품 확인, 환불 가능 상태 전이 |

모든 판매자 API는 shop 소유권을 확인합니다. `IN_DELIVERY`/`DELIVERED`의 취소·반품은 판매자 승인과 반품 확인 뒤 환불합니다. 부분 취소/환불은 orderItem 단위입니다.

## Internal Feign contracts

| Client | Method / Path | 목적 |
|---|---|---|
| UserInternalClient | GET `/api/v1/internal/users/{userUuid}/addresses/{addressUuid}` | 저장 주소 조회 |
| UserInternalClient | GET `/api/v1/internal/users/{userUuid}/addresses/default` | 기본 배송지 조회 |
| ProductInternalClient | POST `/api/v1/internal/stocks/reservations` | 재고 예약 |
| ProductInternalClient | POST `/api/v1/internal/stocks/reservations/{reservationUuid}/release` | 재고 예약 해제 |
| ShopInternalClient | POST `/api/v1/internal/coupons/reservations` | 쿠폰 예약 |
| ShopInternalClient | POST `/api/v1/internal/coupons/reservations/{reservationUuid}/release` | 쿠폰 예약 해제 |

예약 API는 중복 호출 키를 받아야 하며 보상 release는 가능한 한 즉시 실행합니다. 서비스 호스트/포트는 환경 설정에서 주입합니다.

## Error codes

| 코드 | 의미 |
|---|---|
| ORDER4000 | 기본 배송지 없음 또는 유효하지 않은 주문 요청 |
| ORDER4040 | 주문 없음/접근 불가 |
| ORDER4090 | 현재 상태에서 허용되지 않는 주문 전이 |
| PAYMENT4000 | 결제 요청 또는 PG 확인 실패 |
| PAYMENT4040 | 결제 없음/접근 불가 |
| PAYMENT4090 | 결제 상태 충돌 또는 멱등 중복 충돌 |

코드와 세부 매핑은 공통 ErrorCode 등록 및 API Issue 확인 후 확정합니다.

## 탈퇴 이벤트 처리 정책

`auth.user.soft-deleted` 수신 시 CREATED 미결제 주문을 멱등 취소하고 재고/쿠폰 예약을 해제합니다. 활성 운영 주문 테이블의 불필요한 수령인 및 프로필 PII는 즉시 마스킹/삭제합니다. 법정 거래기록과 최소 식별정보만 접근 제한 별도 보관소에 범주별 보존하며 만료 시 해당 사본도 삭제/비식별화합니다: 계약·청약철회 5년, 대금결제·재화공급 5년, 소비자 불만·분쟁처리 해당 시 3년. 필드 단위 범위와 범주별 보존기간은 구현 전 **법무 확인 필요**입니다.
