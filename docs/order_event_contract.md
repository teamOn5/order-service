# order-service 이벤트 계약서 (v1)

> 상태: 초안 v1 · 2026-12-03
> 기준: `common-event` v1.0.0, `AGENTS.md` 4-0 주문·결제 이벤트 흐름, `docs/order_db_ddl.sql`
> 이 문서는 order 모듈이 **발행하는 이벤트**와 **수신을 기대하는 이벤트**의 계약이다. 구독 서비스는 이 문서를 기준으로 개발한다.

---

## 0. 공통 규칙

| 항목 | 규칙 |
|---|---|
| 포맷 | `common-event` `EventEnvelope` (`eventId`, `eventType`, `aggregateType`, `aggregateUuid`, `schemaVersion`, `occurredAt`, `payload`) |
| 직렬화 | `EventJson.toJson` / `fromJson` (String JSON, Kafka `StringSerializer`) |
| eventType | 과거형 PascalCase. payload 클래스명은 `{eventType}Event` (예: `OrderCreatedEvent` → `"OrderCreated"`) |
| 토픽 | **도메인 단위 1개**. 구독자는 토픽을 받고 `eventType`으로 분기한다 |
| Kafka key | `aggregateUuid`. 같은 주문의 이벤트는 같은 파티션으로 가서 **발생 순서가 보장**된다 |
| 식별자 | UUID 문자열만. 내부 Long id 금지 |
| 금액 / 시각 | `long`(원) / `Instant`(UTC) |
| 상태·사유 값 | enum 대신 `String` (모르는 값이 와도 역직렬화가 깨지지 않게) |
| 스키마 변경 | 필드 추가는 하위 호환(받는 쪽은 모르는 필드 무시). 삭제·이름·타입 변경은 `schemaVersion`을 올리고 팀 공유 |
| 멱등 | 모든 구독자는 `eventId`로 중복 처리를 막는다 (`*_processed_events`) |
| 실패 | 재시도 후 실패 시 DLQ `{토픽}.dlq` (예: `order.events.dlq`) |

### 토픽 정리

| 토픽 | 발행 | aggregateType | aggregateUuid (= Kafka key) |
|---|---|---|---|
| `order.events` | order 모듈 | `ORDER` | `orderUuid` |
| `payment.events` | payment 모듈 | `PAYMENT` | `paymentUuid` (주문 1건 = 결제 1건이므로 주문 단위 순서도 보장) |
| `coupon.events` | coupon-service | `COUPON` | `orderUuid` (예약 취소 이벤트, common-event 1.8.1+) |
| (미정) | auth-service | `USER` | `accountUuid` |

> 노션 설계서의 `order.created`, `order.paid` 같은 **이벤트별 토픽은 폐기**한다. 이 문서와 `AGENTS.md`에서 `order.created`처럼 쓴 표기는 "`order.events` 토픽의 `OrderCreated` 이벤트"를 뜻한다.

### 이벤트 한눈에 보기

| eventType | 토픽 | 발행 시점 | 구독 |
|---|---|---|---|
| `OrderCreated` | order.events | 재고·쿠폰 예약 성공 후 주문 저장 | payment, notification |
| `OrderPaid` | order.events | `PaymentApproved` 수신 후 `PAID` 전환 | product, coupon, notification, live, shortform |
| `OrderCancelRequested` | order.events | 사용자·판매자·시스템 취소 요청 | payment |
| `OrderCanceled` | order.events | `PaymentFailed` / `PaymentCanceled` 수신 후 취소 확정 | product, coupon, notification, live, shortform |
| `OrderDeliveryUpdated` | order.events | 운송장 등록, 배송 상태 변경 | notification |
| `OrderCompleted` | order.events | 구매자 구매 확정, 배송 완료 7일 후 자동 확정 | user(마이페이지), notification, 정산 (예정) |
| `PaymentApproved` | payment.events | PG 승인 성공 | order |
| `PaymentFailed` | payment.events | PG 결제 실패 확정 | order |
| `PaymentCanceled` | payment.events | READY 취소, 15분 만료, 환불 성공 | order |
| `PaymentCancelFailed` | payment.events | 환불 실패 | order |
| `CouponReservationCanceled` | coupon.events | 결제 완료 시 쿠폰 예약이 이미 해제돼 있음 | order |
| `AccountWithdrawn` | auth.events | 회원 탈퇴 (common-event 1.10.0+) | order, user |

---

## 1. 공통 payload 타입

### `OrderItemLine` (주문 상품 한 줄)

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `orderItemUuid` | String | ✅ | |
| `shopUuid` | String | ✅ | |
| `productUuid` | String | ✅ | |
| `optionCombinationUuid` | String | | 옵션 없는 상품은 null (product 팀 확정 대기 P1) |
| `quantity` | int | ✅ | |
| `saleUnitPrice` | long | ✅ | 판매가 스냅샷 |
| `lineAmount` | long | ✅ | `saleUnitPrice × quantity` |
| `couponDiscountAmount` | long | ✅ | 이 상품에 배분된 쿠폰 할인액 |
| `purchaseChannel` | String | ✅ | `PRODUCT_PAGE` \| `LIVE` \| `SHORTFORM` |
| `sourceContentUuid` | String | | LIVE = `live_uuid`, SHORTFORM = 숏폼 `public_id`, PRODUCT_PAGE = null |
| `cartItemUuid` | String | | 장바구니 주문일 때 원 장바구니 항목 |

### `AppliedCoupon` (주문에 적용된 쿠폰)

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `issuedCouponUuid` | String | ✅ | coupon-service `user_coupons.public_id` (예약·확정·해제 키) |
| `couponUuid` | String | ✅ | coupon-service `coupons.public_id` |
| `shopUuid` | String | | 판매자 쿠폰이면 해당 쇼핑몰, 플랫폼 쿠폰이면 null |
| `discountAmount` | long | ✅ | 실제 적용 할인액 |

---

## 2. order 모듈이 발행하는 이벤트 (`order.events`)

### 2-1. `OrderCreated`

- **발행 시점**: 재고·쿠폰 `reserve`가 모두 성공하고 주문(`CREATED`)을 저장한 같은 트랜잭션에서 outbox 적재
- **구독**: payment (결제 개시), notification (주문 접수 알림)
- **재고·쿠폰 예약 용도로 쓰지 않는다.** 예약은 주문 생성 시 동기 Feign으로 이미 끝났다.

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `orderUuid` | String | ✅ | |
| `orderNumber` | String | ✅ | 고객 노출 번호 |
| `accountUuid` | String | ✅ | 주문자 (= X-Account-Id) |
| `orderSource` | String | ✅ | `CART` \| `DIRECT` |
| `orderName` | String | ✅ | PG 결제창 표시용 (예: "니트 외 2건") |
| `totalProductAmount` | long | ✅ | |
| `totalDiscountAmount` | long | ✅ | |
| `totalDeliveryFee` | long | ✅ | |
| `finalPaymentAmount` | long | ✅ | **결제 요청 금액. payment는 이 값으로 결제 금액을 검증한다** |
| `items` | List\<OrderItemLine\> | ✅ | |
| `coupons` | List\<AppliedCoupon\> | ✅ | 없으면 빈 배열 |
| `orderedAt` | Instant | ✅ | |

```json
{
  "eventId": "6f1c2a8e-0000-4000-8000-000000000001",
  "eventType": "OrderCreated",
  "aggregateType": "ORDER",
  "aggregateUuid": "0193d001-0000-7000-8000-00000000a001",
  "schemaVersion": 1,
  "occurredAt": "2026-12-03T05:00:00Z",
  "payload": {
    "orderUuid": "0193d001-0000-7000-8000-00000000a001",
    "orderNumber": "ORD20261203000001",
    "accountUuid": "0193c000-0000-7000-8000-0000000000aa",
    "orderSource": "CART",
    "orderName": "울 니트 외 1건",
    "totalProductAmount": 60000,
    "totalDiscountAmount": 5000,
    "totalDeliveryFee": 3000,
    "finalPaymentAmount": 58000,
    "items": [
      {
        "orderItemUuid": "0193d001-1111-7000-8000-000000000001",
        "shopUuid": "0193b0c1-3333-7000-8000-000000000003",
        "productUuid": "0193a000-0000-7000-8000-000000000101",
        "optionCombinationUuid": "0193a000-0000-7000-8000-000000000201",
        "quantity": 2,
        "saleUnitPrice": 20000,
        "lineAmount": 40000,
        "couponDiscountAmount": 5000,
        "purchaseChannel": "LIVE",
        "sourceContentUuid": "0193e000-0000-7000-8000-000000000301",
        "cartItemUuid": "0193f000-0000-7000-8000-000000000401"
      },
      {
        "orderItemUuid": "0193d001-1111-7000-8000-000000000002",
        "shopUuid": "0193b0c1-3333-7000-8000-000000000003",
        "productUuid": "0193a000-0000-7000-8000-000000000102",
        "optionCombinationUuid": "0193a000-0000-7000-8000-000000000202",
        "quantity": 1,
        "saleUnitPrice": 20000,
        "lineAmount": 20000,
        "couponDiscountAmount": 0,
        "purchaseChannel": "PRODUCT_PAGE",
        "sourceContentUuid": null,
        "cartItemUuid": "0193f000-0000-7000-8000-000000000402"
      }
    ],
    "coupons": [
      {
        "issuedCouponUuid": "0193c100-0000-7000-8000-000000000501",
        "couponUuid": "0193c100-0000-7000-8000-000000000601",
        "shopUuid": "0193b0c1-3333-7000-8000-000000000003",
        "discountAmount": 5000
      }
    ],
    "orderedAt": "2026-12-03T05:00:00Z"
  }
}
```

### 2-2. `OrderPaid`

- **발행 시점**: `PaymentApproved` 수신 → 주문 `PAID` 전환과 같은 트랜잭션
- **구독**
  - product: 재고 `confirm` (예약 키 = `orderUuid`), `cartItemUuid`가 있는 상품의 장바구니 정리
  - coupon: `coupons[].issuedCouponUuid` 사용 확정
  - notification: 결제 완료 알림
  - live / shortform: `purchaseChannel` · `sourceContentUuid` 기준 판매 집계 (필요 시)

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `orderUuid` | String | ✅ | |
| `orderNumber` | String | ✅ | |
| `accountUuid` | String | ✅ | |
| `paymentUuid` | String | ✅ | |
| `paidAmount` | long | ✅ | |
| `items` | List\<OrderItemLine\> | ✅ | |
| `coupons` | List\<AppliedCoupon\> | ✅ | |
| `paidAt` | Instant | ✅ | |

### 2-3. `OrderCancelRequested`

- **발행 시점**: 사용자 취소(결제 전·후), 판매자 취소/반품 승인, 시스템 취소(쿠폰 예약 해제 후 결제, 탈퇴 회원의 미결제 주문 등). 주문은 `CANCEL_REQUESTED`가 된다.
- **구독**: payment만. **재고·쿠폰 서비스는 이 이벤트로 아무것도 하지 않는다.** (해제는 `OrderCanceled`에서)
- 한 주문에 처리 중인 취소 요청은 1건만 허용한다. (`CANCEL_REQUESTED` 상태에서 새 취소 요청은 409)

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `orderUuid` | String | ✅ | |
| `cancelRequestUuid` | String | ✅ | **이 취소 요청의 상관관계 키.** payment는 결과 이벤트에 그대로 돌려준다 |
| `accountUuid` | String | ✅ | |
| `cancelType` | String | ✅ | `FULL` \| `PARTIAL` |
| `orderItemUuids` | List\<String\> | ✅ | 취소 대상. FULL이면 남은 전체 |
| `refundAmount` | long | ✅ | **order가 계산한 환불 요청 금액** (결제 전 취소면 0). 계산 규칙은 `AGENTS.md` 4-1 확정 대기 |
| `requestedBy` | String | ✅ | `BUYER` \| `SELLER` \| `SYSTEM` |
| `reason` | String | ✅ | `BUYER_REQUEST` \| `SELLER_REQUEST`(판매자 직접 취소, `requestedBy=SELLER`) \| `COUPON_RESERVATION_RELEASED`(`requestedBy=SYSTEM`, 3-2) \| `SELLER_APPROVED_RETURN` \| `USER_WITHDRAWN` 등 |
| `reasonDetail` | String | | 사용자 입력 사유. 판매자 취소(`SELLER_REQUEST`)는 항상 있음 |
| `requestedAt` | Instant | ✅ | |

### 2-4. `OrderCanceled`

- **발행 시점**: 아래 결제 이벤트를 받아 취소를 확정할 때만
  - `PaymentFailed` (결제 실패)
  - `PaymentCanceled` (READY 취소, 15분 만료, 환불 성공)
- **구독**
  - product: `wasPaid=false`면 재고 `release`(예약 해제), `true`면 재고 복원
  - coupon: `restoredCoupons`의 쿠폰 해제/복원
  - notification: 취소·환불 알림
  - live / shortform: 판매 집계 차감 (필요 시)
- **이 이벤트가 재고·쿠폰을 되돌리는 유일한 신호다.**

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `orderUuid` | String | ✅ | |
| `orderNumber` | String | ✅ | |
| `accountUuid` | String | ✅ | |
| `cancelType` | String | ✅ | `FULL` \| `PARTIAL` |
| `wasPaid` | boolean | ✅ | 결제 완료 후 취소(=환불)인지. 재고 해제(release)와 복원(restore) 구분용 |
| `canceledItems` | List\<OrderItemLine\> | ✅ | 이번에 취소된 상품만 |
| `restoredCoupons` | List\<AppliedCoupon\> | ✅ | 되돌릴 쿠폰. 부분 취소 시 쿠폰 복원 여부는 `AGENTS.md` 4-1 확정 대기 (확정 전에는 FULL일 때만 포함) |
| `refundedAmount` | long | ✅ | 결제 전 취소·실패·만료면 0 |
| `reason` | String | ✅ | `PAYMENT_FAILED` \| `PAYMENT_EXPIRED` \| `BUYER_REQUEST` \| `SELLER_REQUEST` \| `COUPON_RESERVATION_RELEASED` \| `SELLER_APPROVED_RETURN` \| `USER_WITHDRAWN` |
| `cancelRequestUuid` | String | | `OrderCancelRequested`에서 시작된 취소면 그 키, 결제 실패·만료면 null |
| `canceledAt` | Instant | ✅ | |

### 2-5. `OrderDeliveryUpdated`

- **발행 시점**: 판매자 운송장 등록(`IN_DELIVERY`), 배송 완료(`DELIVERED`) 등 쇼핑몰 주문 단위 배송 상태 변경
- **구독**: notification

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `orderUuid` | String | ✅ | |
| `orderShopUuid` | String | ✅ | 묶음배송 단위 |
| `shopUuid` | String | ✅ | |
| `accountUuid` | String | ✅ | 알림 수신자 |
| `deliveryStatus` | String | ✅ | `READY_FOR_SHIPPING` \| `IN_DELIVERY` \| `DELIVERED` \| `RETURN_REQUESTED` \| `RETURNED` |
| `courierCompany` | String | | |
| `trackingNumber` | String | | |
| `orderItemUuids` | List\<String\> | ✅ | |
| `updatedAt` | Instant | ✅ | |

### 2-6. `OrderCompleted`

- **발행 시점**: 구매자 구매 확정(`POST /api/v1/orders/{orderId}/confirm`), 마지막 배송 완료 7일 후 자동 확정. 주문 전체 단위이며 주문당 한 번만 발행한다
- **구독**: user(마이페이지 집계), notification, 정산 (예정)
- payload 클래스: common-event `OrderCompletedEvent` (1.9.0+)

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `orderUuid` | String | ✅ | |
| `orderNumber` | String | ✅ | |
| `accountUuid` | String | ✅ | |
| `completedBy` | String | ✅ | `BUYER` \| `SYSTEM` |
| `items` | List\<OrderItemLine\> | ✅ | 확정된 주문 상품 전체 |
| `completedAt` | Instant | ✅ | |

---

## 3. order 모듈이 수신을 기대하는 이벤트

> payment 이벤트의 전체 payload와 발행 규칙은 [payment_event_contract.md](payment_event_contract.md)(#103)를 본다. 아래는 order가 처리하는 데 쓰는 필드다. common-event에는 결제 백로그 P-15에서 추가한다.

### 3-1. `payment.events`

| eventType | 필수 필드 | order 처리 |
|---|---|---|
| `PaymentApproved` | `paymentUuid`, `orderUuid`, `approvedAmount`, `method`, `approvedAt` | 금액이 `finalPaymentAmount`와 같은지 확인 → `PAID` + `OrderPaid` |
| `PaymentFailed` | `paymentUuid`, `orderUuid`, `failCode`, `failMessage`, `failedAt` | `CANCELED` + `OrderCanceled(reason=PAYMENT_FAILED, wasPaid=false)` |
| `PaymentCanceled` | `paymentUuid`, `orderUuid`, `cancelRequestUuid`(만료면 null), `cancelType`, `orderItemUuids`(만료면 빈 배열), `canceledAmount`, `reason`(`EXPIRED` \| `CANCEL_REQUESTED`), `canceledAt` | `CANCELED` / `PARTIALLY_CANCELED` + `OrderCanceled` |
| `PaymentCancelFailed` | `paymentUuid`, `orderUuid`, `cancelRequestUuid`, `failCode`, `failMessage`, `failedAt` | `status_before_cancel`로 복귀, 재고·쿠폰 유지, 사용자 알림 |

- `PROCESSING` / PG `UNKNOWN` 상태에서는 payment가 어떤 이벤트도 보내지 않는다. order는 `CREATED`를 유지한다.
- order는 `cancelRequestUuid`가 현재 대기 중인 취소 요청과 다르면 무시한다. (오래된 결과가 늦게 도착한 경우)
- 반품 승인(`SELLER_APPROVED_RETURN`) 취소: `PaymentCanceled`면 주문 `CANCELED`, 쇼핑몰 묶음 배송 `RETURNED`, 상품 `REFUNDED`, 반품 신청 `COMPLETED`. `PaymentCancelFailed`면 주문 `PAID`로 돌아가고 묶음·상품은 `RETURN_REQUESTED`, 반품 신청은 `REQUESTED`로 돌아가 판매자가 다시 승인할 수 있다.

### 3-2. `coupon.events`

coupon-service는 예약 후 1시간 동안 확정·해제 이벤트가 없으면 예약을 자동 해제한다. 그 뒤에 `OrderPaid`를 받으면 쿠폰을 차감하지 않고 이 이벤트를 발행한다. 할인 근거가 사라졌으므로 order는 주문 전체를 취소하고 결제액 전부를 환불 요청한다.

| eventType | 필수 필드 | order 처리 |
|---|---|---|
| `CouponReservationCanceled` (common-event 1.8.1+) | `orderUuid`, `shopUuid`, `reason`(`PAID_AFTER_RESERVATION_RELEASED`), `canceledAt` | `CANCEL_REQUESTED` + `OrderCancelRequested(FULL, requestedBy=SYSTEM, reason=COUPON_RESERVATION_RELEASED)` |

- 쿠폰이 여러 장이면 장마다 이벤트가 온다. 첫 이벤트만 취소를 요청하고, 이미 취소 요청 중이거나 취소된 주문이면 건너뛴다.
- 배송이 시작됐거나 이미 끝난 주문은 취소하지 않고 에러 로그만 남긴다. 환불은 운영자가 처리한다.
- 그 밖의 `coupon.events` eventType은 처리하지 않고 건너뛴다.

### 3-3. 회원 탈퇴 (auth-service)

| eventType | 토픽 / key | payload | order 처리 |
|---|---|---|---|
| `AccountWithdrawn` (common-event 1.10.0+) | `auth.events` / `accountUuid` | `accountUuid`(String), `withdrawnAt` | 탈퇴 회원의 `CREATED` 주문마다 `CANCEL_REQUESTED` + `OrderCancelRequested(FULL, requestedBy=SYSTEM, reason=USER_WITHDRAWN)` |

- eventId로 한 번만 처리한다. auth는 Outbox eventId를 그대로 봉투 eventId로 보내므로 재전송도 같은 이벤트로 걸러진다.
- 결제된(`PAID` 이후) 주문은 그대로 둔다. 배송·자동 구매 확정이 그대로 진행된다.
- 목록 조회 뒤 결제가 먼저 반영된 주문은 건너뛰고, 결제 반영과 겹쳐 낙관적 락이 충돌하면 Consumer 재시도 때 다시 판단한다.
- 개인정보 마스킹(`personal_info_masked_at`)은 AGENTS.md 4-1 보존 기간 결정 후 진행한다.

### 3-4. 재고 확정 거절 (product-service)

product-service는 재고 예약이 만료된 뒤 결제 완료 주문의 재고 확정을 거절하면 이 이벤트를 발행한다(product-service#33). common-event 봉투가 아닌 product 자체 JSON이다.

| type | 토픽 / key | payload | order 처리 |
|---|---|---|---|
| `InventoryConfirmationRejected` | `product.events`(`livepick.inventory.product-topic`) / `orderId` | `eventId`(UUID), `type`, `orderId`(주문 UUID) | `CANCEL_REQUESTED` + `OrderCancelRequested(FULL, requestedBy=SYSTEM, reason=INVENTORY_RESERVATION_RELEASED)` |

- eventId로 한 번만 처리한다. 다른 `type`은 건너뛴다.
- 건너뛰는 조건은 3-2 쿠폰 예약 해제와 같다. 없는 주문, 이미 취소 요청 중이거나 취소된 주문은 로그만 남기고, 배송이 시작된 주문은 에러 로그를 남긴 뒤 운영자가 환불한다.
- common-event에 재고 이벤트가 추가되면 봉투 형식으로 전환한다.

---

## 4. 시나리오별 이벤트 순서

```
[정상 결제]
OrderCreated → PaymentApproved → OrderPaid

[결제 실패]
OrderCreated → PaymentFailed → OrderCanceled(PAYMENT_FAILED, wasPaid=false)

[15분 미결제 만료]
OrderCreated → PaymentCanceled(EXPIRED) → OrderCanceled(PAYMENT_EXPIRED, wasPaid=false)

[결제 전 사용자 취소]
OrderCreated → OrderCancelRequested(refundAmount=0) → PaymentCanceled → OrderCanceled(BUYER_REQUEST, wasPaid=false)

[결제 후 부분 취소]
… OrderPaid → OrderCancelRequested(PARTIAL) → PaymentCanceled(PARTIAL) → OrderCanceled(PARTIAL, wasPaid=true)

[환불 실패]
… OrderPaid → OrderCancelRequested → PaymentCancelFailed → (주문 PAID 복귀, 이벤트 없음)

[쿠폰 예약 자동 해제 후 결제]
OrderCreated → (쿠폰 예약 1시간 경과로 자동 해제) → PaymentApproved → OrderPaid
→ CouponReservationCanceled(쿠폰마다) → OrderCancelRequested(SYSTEM, COUPON_RESERVATION_RELEASED)
→ PaymentCanceled → OrderCanceled(COUPON_RESERVATION_RELEASED, wasPaid=true)

[결제 중 취소가 겹침]
OrderCreated → OrderCancelRequested → PaymentApproved(먼저 승인됨) → OrderPaid
→ payment가 취소 요청을 이어서 환불 처리 → PaymentCanceled → OrderCanceled(wasPaid=true)
```

마지막 시나리오에서 payment는 승인 직후 대기 중인 취소 요청을 환불로 처리해야 한다. (결제 백로그 P-12)

---

## 5. 다른 팀 영향 · 확인 필요

| 대상 | 내용 |
|---|---|
| **common-module 담당** | `common-event`에 `order` · `payment` 도메인 패키지(payload record, `{도메인}EventType`)와 `EventTopics.ORDER_EVENTS = "order.events"`, `PAYMENT_EVENTS = "payment.events"` 추가 필요. common-module 배포(새 버전)가 선행돼야 각 서비스가 쓸 수 있다 |
| **payment 모듈 (결제 백로그)** | 3-1 필드 충족, `cancelRequestUuid` 반환, `PaymentCancelFailed` 신설, 결제 중 취소가 겹칠 때의 처리, `payment` payload record 작성 |
| **product 담당** | `OrderPaid`(재고 confirm, 장바구니 정리)와 `OrderCanceled`(`wasPaid`로 release/restore 구분) 구독. 재고 예약 키 = `orderUuid` |
| **coupon 담당** | `OrderPaid`(사용 확정)와 `OrderCanceled`(해제/복원) 구독. 쿠폰 키 = `issuedCouponUuid` |
| **notification 담당** | `OrderCreated`, `OrderPaid`, `OrderCanceled`, `OrderDeliveryUpdated`, `OrderCompleted` 구독 |
| **live / shortform 담당** | 판매 집계가 필요하면 `OrderPaid` / `OrderCanceled`의 `purchaseChannel`, `sourceContentUuid` 사용 |
| **auth 담당** | Kafka relay 구현과 탈퇴 이벤트(최소 `accountUuid`, `withdrawnAt`) 발행. **완료**: auth #30·#33, `auth.events` / `AccountWithdrawn` |
| **노션 설계서** | 이벤트별 토픽(`order.created` 등) → `order.events` 단일 토픽으로 변경 반영 필요 |
