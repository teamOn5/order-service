# payment API 명세 (v1)

> 상태: 확정 v1 · 2026-12-07 (#103)
> 테이블은 [payment_db_ddl.sql](payment_db_ddl.sql), 이벤트는 [payment_event_contract.md](payment_event_contract.md)를 본다.

## 0. 공통

| 항목 | 규칙 |
|---|---|
| 경로 | `/api/v1/payments/**`, `PaymentController` (Gateway가 prefix 없이 order-service로 보냄, P-16) |
| 인증 | Gateway가 넣는 `X-Account-Id`(계정 UUID). 없으면 `401 COMMON4010`. 다른 사람의 결제는 `404 PAYMENT4040`으로 숨긴다 |
| 응답 | `ApiResponses`로 만든 `ResponseEntity<ApiResponse<T>>` |
| 식별자 | `paymentId` = `payments.payment_uuid` = 토스 `orderId`. `orderId` = 주문 UUID |
| 금액·시각 | 금액은 `long`(원). 시각은 시간대 없는 ISO-8601(`LocalDateTime`, 예: `2026-12-07T14:15:00`)로 서버 기본 시간대 기준이다. 이벤트 payload 시각만 UTC(`Instant`)다 |
| PG | 토스페이먼츠 결제위젯 v2. 서버는 결제위젯 시크릿 키(`TOSS_PAYMENTS_SECRET_KEY` 환경변수)로 승인·취소·조회를 호출한다 |

### 결제 상태

| status | 뜻 | 다음 상태 |
|---|---|---|
| `READY` | 결제 대기. 15분 안에 결제위젯으로 결제할 수 있다 | `PROCESSING`, `EXPIRED`, `FAILED`, `CANCELED` |
| `PROCESSING` | 토스 승인 요청 중이거나 결과를 모름(거래 `UNKNOWN`). 만료시키지 않는다 | `APPROVED`, `FAILED` |
| `APPROVED` | 승인 완료 | `PARTIALLY_CANCELED`, `CANCELED` |
| `FAILED` | 결제 실패 확정 | - |
| `EXPIRED` | 15분 미결제 만료 | - |
| `PARTIALLY_CANCELED` | 일부 환불 (D-5 결정 후) | `CANCELED` |
| `CANCELED` | 결제 전 취소 또는 전체 환불 | - |

## 1. 결제 흐름 (프론트 기준)

```
1. POST /api/v1/orders                       → 주문 생성, orderId 받음
2. GET  /api/v1/payments/orders/{orderId}    → 결제 준비 정보 (409 PAYMENT4090이면 0.5~1초 뒤 다시 조회)
3. 결제위젯 v2
   tossPayments = TossPayments(clientKey)                       // 결제위젯 클라이언트 키, 프론트 환경변수
   widgets = tossPayments.widgets({ customerKey })
   widgets.setAmount({ currency: "KRW", value: amount })
   widgets.renderPaymentMethods(...), renderAgreement(...)
   widgets.requestPayment({ orderId: paymentId, orderName, successUrl, failUrl })
4-a. successUrl?paymentKey=&orderId=&amount=  → POST /api/v1/payments/{orderId}/confirm
4-b. failUrl?code=&message=&orderId=          → POST /api/v1/payments/{orderId}/fail
```

- 사용자가 결제창을 닫거나 취소(`PAY_PROCESS_CANCELED`)해도 결제는 `READY`로 남는다. 15분 안에 2단계부터 다시 하면 된다.
- 결제 결과(`APPROVED`)가 주문에 반영되는 것은 이벤트로 비동기다. 프론트는 승인 응답을 받은 뒤 주문 상세에서 `PAID`를 확인한다.

## 2. API

### 2-1. 결제 준비 조회 `GET /api/v1/payments/orders/{orderId}`

결제위젯에 넘길 값을 준다. 상태와 상관없이 현재 결제를 돌려주고, 프론트는 `status`가 `READY`일 때만 위젯을 띄운다.

응답 `200`

| 필드 | 타입 | 설명 |
|---|---|---|
| `paymentId` | String | 토스 `orderId`로 넘긴다 |
| `orderId` | String | 주문 UUID |
| `orderName` | String | 토스 `orderName` |
| `amount` | long | `setAmount`에 넘길 금액 |
| `customerKey` | String | 계정 UUID. `widgets({ customerKey })` |
| `status` | String | 결제 상태 |
| `expiresAt` | String | 결제 가능 마감 시각 |

| 오류 | 경우 |
|---|---|
| `409 PAYMENT4090` | 아직 결제가 만들어지지 않음 (`OrderCreated` 미도착). 잠시 뒤 다시 조회 |
| `404 PAYMENT4040` | 다른 사람의 결제 |

- payment는 order를 조회하지 않으므로 없는 주문 ID도 `409`가 된다. 프론트는 재시도 횟수를 제한한다(예: 5회).

### 2-2. 결제 승인 `POST /api/v1/payments/{paymentId}/confirm`

successUrl로 받은 값으로 토스 승인을 요청한다.

요청

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `paymentKey` | String | ✅ | 토스 `paymentKey` (200자 이하) |
| `amount` | long | ✅ | successUrl의 `amount` |

처리

1. 본인 결제인지, `amount`가 `payments.amount`와 같은지 확인한다. 다르면 토스를 부르지 않는다.
2. `READY`이고 만료 전이면 `PROCESSING` + `payment_key` 저장, 승인 거래(`APPROVE`, `PROCESSING`)를 만든다. 동시에 시작해 낙관적 락 충돌이 나면 한 번 다시 읽어 현재 상태로 응답한다(`409 PAYMENT4091` 등).
3. 트랜잭션 밖에서 토스 승인 API를 부른다. (`Idempotency-Key` = 거래 UUID)
4. 결과 반영 (각각 한 트랜잭션, Outbox 포함)
   - 성공: `APPROVED`, 결제수단·영수증·승인 시각 저장 + `PaymentApproved`
   - 실패(카드 거절 등 결제 실패로 확정된 오류): `FAILED` + `PaymentFailed`
   - 타임아웃·5xx·네트워크 오류·결과를 판단할 수 없는 오류: 거래 `UNKNOWN`, 결제 `PROCESSING` 유지, 이벤트 없음 (P-14 보정)
   - 성공 응답이어도 토스 상태가 `DONE`이 아니거나 금액·paymentKey가 다르면 승인으로 확정하지 않고 `UNKNOWN`으로 둔다 (error 로그).
   - 결과 반영(트랜잭션 2)이 실패하면 거래·결제가 `PROCESSING`으로 남고 `202`로 응답한다. 보정(P-14)이 오래된 `PROCESSING` 승인 거래도 확인한다.
   - 토스 오류 코드별 분류는 4장을 따른다. 우리 쪽 설정 오류(잘못된 키 등)는 사용자 결제 실패로 보지 않고 `UNKNOWN`으로 둔다.

응답

| HTTP | 경우 | data |
|---|---|---|
| `200` | 승인 성공, 또는 같은 `paymentKey`로 이미 승인된 결제 (재요청) | `paymentId`, `orderId`, `status=APPROVED`, `amount`, `method`, `approvedAt`, `receiptUrl` |
| `202` | 결과 확인 중 (`UNKNOWN`, 또는 토스 호출 뒤 결과 저장 실패). 본문 `status=202`, `code=COMMON2020` | `paymentId`, `orderId`, `status=PROCESSING`, `amount` |

| 오류 | 경우 |
|---|---|
| `400 COMMON4000` | 요청 형식 오류 |
| `400 PAYMENT4000` | 금액 불일치 (상태 변경 없음) |
| `402 PAYMENT4020` | 토스가 결제를 거절함. 결제는 `FAILED`, 주문은 취소된다. `errors[0]` = `{field: "failCode", value: 토스 코드, reason: 토스 메시지}` |
| `404 PAYMENT4040` | 결제가 없거나 다른 사람의 결제 |
| `409 PAYMENT4091` | 이미 승인 처리 중 (`PROCESSING`) |
| `409 PAYMENT4092` | 결제할 수 없는 상태 (`EXPIRED`, `FAILED`, `CANCELED` 등, 또는 `expires_at` 경과) |

### 2-3. 결제 실패 `POST /api/v1/payments/{paymentId}/fail`

failUrl로 받은 값을 알린다.

요청

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `code` | String | ✅ | 토스 오류 코드 (100자 이하) |
| `message` | String | | 토스 오류 메시지 (500자 이하) |

처리

- `PAY_PROCESS_CANCELED`(사용자 취소): 상태를 바꾸지 않는다. `READY`로 남아 다시 결제할 수 있다.
- 그 밖의 코드: `READY`면 `FAILED` + `PaymentFailed(failCode=code)`. 주문은 취소된다.
- `READY`가 아니면 상태를 바꾸지 않고 현재 상태를 돌려준다. (승인 중·완료된 결제를 실패 리다이렉트로 덮지 않음)

응답 `200`: `paymentId`, `orderId`, `status`

| 오류 | 경우 |
|---|---|
| `400 COMMON4000` | 요청 형식 오류 |
| `404 PAYMENT4040` | 결제가 없거나 다른 사람의 결제 |

### 2-4. 결제 조회 `GET /api/v1/payments/{paymentId}`

응답 `200`

| 필드 | 타입 | 설명 |
|---|---|---|
| `paymentId` | String | |
| `orderId` | String | |
| `status` | String | |
| `amount` | long | 결제 요청 금액 |
| `canceledAmount` | long | 누적 환불 금액 |
| `method` | String | 승인 전이면 null |
| `approvedAt` | String | 승인 전이면 null |
| `receiptUrl` | String | 승인 전이면 null |
| `failCode` · `failMessage` | String | `FAILED`일 때만 |

| 오류 | 경우 |
|---|---|
| `404 PAYMENT4040` | 결제가 없거나 다른 사람의 결제 |

## 3. 에러 코드 (`PaymentErrorCode`)

코드 규칙은 convention.md와 같다: `PAYMENT` + HTTP 상태 3자리 + 순번.

| 상수 | 코드 | HTTP | 메시지 |
|---|---|---|---|
| `PAYMENT_AMOUNT_MISMATCH` | `PAYMENT4000` | 400 | 결제 금액이 주문 금액과 다릅니다. |
| `INVALID_PAYMENT_INFO` | `PAYMENT4001` | 400 | 결제 금액은 1원 이상이어야 하고, 주문명은 1~100자, 결제 키는 1~200자, 실패 코드는 1~100자여야 합니다. (도메인 생성·전이 값 검증, #107) |
| `INVALID_OUTBOX_EVENT` | `PAYMENT4002` | 400 | 이벤트 타입은 50자, 집계 타입은 30자, 토픽은 100자 이하여야 하고 본문이 있어야 합니다. (Outbox 저장 값 검증, #116) |
| `PAYMENT_REJECTED` | `PAYMENT4020` | 402 | 결제가 승인되지 않았습니다. |
| `PAYMENT_NOT_FOUND` | `PAYMENT4040` | 404 | 결제를 찾을 수 없습니다. |
| `PAYMENT_NOT_READY` | `PAYMENT4090` | 409 | 결제를 준비하고 있습니다. 잠시 후 다시 시도해 주세요. |
| `PAYMENT_IN_PROGRESS` | `PAYMENT4091` | 409 | 결제를 처리하고 있습니다. |
| `INVALID_PAYMENT_STATUS` | `PAYMENT4092` | 409 | 현재 결제 상태에서 처리할 수 없습니다. |
| `INVALID_OUTBOX_STATUS_TRANSITION` | `PAYMENT4093` | 409 | 이미 발행했거나 발행을 포기한 이벤트입니다. (Outbox 릴레이, #116) |

필요한 코드는 구현하는 이슈에서 이 표에 이어 추가한다.

## 4. 토스 호출 결과 분류 (#125)

`PaymentGatewayClient`는 토스 응답을 셋으로 나눈다.

| 결과 | 기준 | 처리 |
|---|---|---|
| `SUCCESS` | 2xx | 응답 반영 |
| `FAILED` | 4xx이고 아래 거절 코드 | 결제 실패·환불 실패로 확정 |
| `UNKNOWN` | 그 밖의 모든 경우: 목록에 없는 코드, 5xx, 타임아웃·네트워크 오류, JSON이 아닌 응답 | 거래 `UNKNOWN`, 조회로 보정 (P-14) |

토스는 타임아웃·5xx일 때 요청이 처리됐을 수 있으니 결제를 조회해 확인하라고 안내한다. 승인된 결제를 실패로 잘못 닫지 않도록, 사용자 결제가 확실히 안 된 코드만 `FAILED`로 본다.

### 승인 거절 코드 (`FAILED`)

| 분류 | 코드 |
|---|---|
| 카드사·결제사 거절 | `REJECT_CARD_COMPANY`, `REJECT_CARD_PAYMENT`, `REJECT_ACCOUNT_PAYMENT`, `REJECT_TOSSPAY_INVALID_ACCOUNT`, `INVALID_REJECT_CARD`, `FDS_ERROR` |
| 카드·계좌 정보 | `INVALID_CARD_NUMBER`, `INVALID_CARD_EXPIRATION`, `INVALID_STOPPED_CARD`, `INVALID_CARD_LOST_OR_STOLEN`, `INVALID_PASSWORD`, `INVALID_ACCOUNT_INFO_RE_REGISTER`, `RESTRICTED_TRANSFER_ACCOUNT`, `EXCEED_MAX_AUTH_COUNT` |
| 한도 | `EXCEED_MAX_DAILY_PAYMENT_COUNT`, `EXCEED_MAX_PAYMENT_AMOUNT`, `EXCEED_MAX_ONE_DAY_AMOUNT`, `EXCEED_MAX_ONE_DAY_WITHDRAW_AMOUNT`, `EXCEED_MAX_ONE_TIME_WITHDRAW_AMOUNT`, `EXCEED_MAX_AMOUNT`, `EXCEED_MAX_MONTHLY_PAYMENT_AMOUNT` |
| 할부·포인트·금액 | `EXCEED_MAX_CARD_INSTALLMENT_PLAN`, `INVALID_CARD_INSTALLMENT_PLAN`, `NOT_SUPPORTED_INSTALLMENT_PLAN_CARD_OR_MERCHANT`, `NOT_SUPPORTED_MONTHLY_INSTALLMENT_PLAN`, `NOT_ALLOWED_POINT_USE`, `BELOW_MINIMUM_AMOUNT` |
| 시간 | `NOT_AVAILABLE_PAYMENT`, `NOT_AVAILABLE_BANK`, `NOT_FOUND_PAYMENT_SESSION`(결제 인증 후 10분 경과) |

`UNKNOWN`으로 두는 대표 코드는 다음과 같다.
- `ALREADY_PROCESSED_PAYMENT`, `ALREADY_PROCESSING_REQUEST`: 이미 승인됐을 수 있다.
- `PROVIDER_ERROR`, `CARD_PROCESSING_ERROR`: 일시 오류다.
- `UNAUTHORIZED_KEY`, `INVALID_API_KEY`, `INCORRECT_BASIC_AUTH_FORMAT`, `INVALID_REQUEST`, `FORBIDDEN_REQUEST`, `NOT_FOUND_TERMINAL_ID`, `INVALID_UNREGISTERED_SUBMALL`, `NOT_REGISTERED_BUSINESS`, `INVALID_AUTHORIZE_AUTH`, `UNAPPROVED_ORDER_ID`: 우리 설정이나 연동 오류다.
- `NOT_FOUND_PAYMENT`
- 모든 5xx

### 취소 거절 코드 (`FAILED`)

`NOT_CANCELABLE_AMOUNT`, `NOT_CANCELABLE_PAYMENT`, `NOT_CANCELABLE_PAYMENT_FOR_DORMANT_USER`, `EXCEED_MAX_REFUND_DUE`, `EXCEED_CANCEL_LIMIT`, `EXCEED_CANCEL_AMOUNT_DISCOUNT_AMOUNT`, `NOT_MATCHES_REFUNDABLE_AMOUNT`, `NOT_ALLOWED_PARTIAL_REFUND`, `NOT_ALLOWED_PARTIAL_REFUND_WAITING_DEPOSIT`, `REFUND_REJECTED`, `INVALID_REFUND_ACCOUNT_INFO`, `INVALID_REFUND_ACCOUNT_NUMBER`, `INVALID_BANK`, `FORBIDDEN_BANK_REFUND_REQUEST`, `FAILED_CLOSED_ACCOUNT_REFUND`

`ALREADY_CANCELED_PAYMENT`, `ALREADY_REFUND_PAYMENT`(이미 환불됐을 수 있음), `PROVIDER_ERROR`, `FORBIDDEN_CONSECUTIVE_REQUEST`, 5xx는 `UNKNOWN`이다.

### 조회

조회는 결과를 확인하려고 부르는 것이므로 오류는 모두 `UNKNOWN`이다. 결제위젯 키(`test_gsk`, `live_gsk`)로는 `GET /v1/payments/orders/{orderId}`를 쓸 수 없으므로 `GET /v1/payments/{paymentKey}`로만 조회한다.

### 호출 설정

| 항목 | 값 |
|---|---|
| base URL | `payment.toss.base-url` (`https://api.tosspayments.com`) |
| 인증 | `Authorization: Basic base64({TOSS_PAYMENTS_SECRET_KEY}:)`. 키가 없으면 기동하지 않는다 (`local` 제외) |
| 로컬 | `local` 프로필은 대체 구현(`LocalPaymentGatewayClient`)을 쓴다. `local,toss`로 띄우면 결제만 실제 토스 테스트 API를 부르고, 이때는 테스트 시크릿 키가 필요하다 |
| 멱등키 | 승인은 `Idempotency-Key` = 거래 UUID, 취소는 `cancelRequestUuid`. 토스는 15일 동안 같은 키의 첫 응답을 돌려준다. 취소는 한 트랜잭션 안에서 토스를 호출하므로, 롤백 뒤 재처리해도 같은 환불로 알아보게 취소 요청 키를 쓴다 |
| 타임아웃 | 연결 3초, 응답 30초 |
| `local` 프로필 | 대체 구현. paymentKey가 `fail_`로 시작하면 거절, `unknown_`이면 `UNKNOWN`(조회하면 `DONE`), 그 밖은 성공 |
