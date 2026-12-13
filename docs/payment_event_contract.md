# payment 이벤트 계약서 (v1)

> 상태: 확정 v1 · 2026-12-07 (#103)
> 공통 규칙(Envelope, 직렬화, 멱등, DLQ)은 [order_event_contract.md](order_event_contract.md) 0장과 같다. 이 문서는 payment 모듈이 **받는 이벤트**와 **보내는 이벤트**만 다룬다.

## 0. 요약

| 방향 | 토픽 | eventType | 처리·발행 시점 |
|---|---|---|---|
| 수신 | `order.events` (group `payment`) | `OrderCreated` | 결제 `READY` 생성 (P-04) |
| 수신 | `order.events` | `OrderCancelRequested` | READY 취소 또는 환불 (P-11·12) |
| 수신 | `order.events` | 그 밖의 eventType | 처리하지 않고 건너뛴다 (멱등 로그에도 남기지 않음) |
| 발행 | `payment.events` | `PaymentApproved` | 토스 승인 성공 (P-07, P-14) |
| 발행 | `payment.events` | `PaymentFailed` | 결제 실패 확정: 실패 리다이렉트(사용자 취소 제외), 승인 거절 (P-07·08, P-14) |
| 발행 | `payment.events` | `PaymentCanceled` | READY 취소, 15분 만료, 환불 성공 (P-10·11) |
| 발행 | `payment.events` | `PaymentCancelFailed` | 환불 실패 확정 (P-11) |

- 발행: aggregateType `PAYMENT`, aggregateUuid(= Kafka key) `paymentUuid`, schemaVersion `1`. 상태 변경과 같은 트랜잭션에서 `payment_outbox`에 저장하고 릴레이가 보낸다.
- 수신: `payment_processed_events`에 eventId를 남겨 중복을 막는다. 상태 변경과 같은 트랜잭션.
- PG 결과를 모르면(`UNKNOWN`) 어떤 이벤트도 보내지 않는다. 사용자 결제창 취소(`PAY_PROCESS_CANCELED`)도 이벤트를 보내지 않는다.

## 1. 수신 이벤트 (common-event `com.msa.common.event.order`)

### 1-1. `OrderCreated`

payment가 쓰는 필드만 적는다. 전체는 order_event_contract.md 2-1.

| 필드 | 저장 위치 | 비고 |
|---|---|---|
| `orderUuid` | `payments.order_uuid` | 이미 있으면 새로 만들지 않는다 (유니크) |
| `accountUuid` | `payments.account_uuid` | 본인 확인, `customerKey` |
| `orderName` | `payments.order_name` | |
| `finalPaymentAmount` | `payments.amount` | |
| `orderedAt` | `payments.expires_at` = `orderedAt + 15분` | 이벤트가 늦게 와도 결제 가능 시간이 늘어나지 않게 주문 시각 기준 |

- `paymentUuid`는 payment가 새로 만든다(UUID). 토스 `orderId`로 쓴다.
- `finalPaymentAmount`가 0인 주문은 생기지 않는다고 본다. 0이 오면 처리하지 않고 DLQ로 보낸다 (전액 할인 주문 정책이 생기면 따로 정한다).
- 받았을 때 `orderedAt + 15분`이 이미 지났어도 `READY`로 만든다. 만료 스케줄러가 곧 `EXPIRED`로 바꾸고 `PaymentCanceled(EXPIRED)`를 보내서 주문이 취소된다.

### 1-2. `OrderCancelRequested`

| 필드 | 쓰임 |
|---|---|
| `orderUuid` | 결제 조회 |
| `cancelRequestUuid` | 결과 이벤트에 그대로 돌려줌. 같은 요청으로 두 번 환불하지 않는 키 (`payment_transactions.cancel_request_uuid` 유니크) |
| `cancelType` | `FULL`만 처리. `PARTIAL`은 D-5 결정 전까지 `PaymentCancelFailed(failCode=PARTIAL_CANCEL_NOT_SUPPORTED)` |
| `orderItemUuids` | 결과 이벤트에 그대로 돌려줌 |
| `refundAmount` | 환불 금액. 결제 전 취소면 0 |

결제 상태별 처리

| 결제 상태 | 처리 | 결과 이벤트 |
|---|---|---|
| 결제 없음 | 예외로 재시도 → 끝내 없으면 DLQ. 두 이벤트는 같은 key(`orderUuid`)라 순서대로 오므로 `OrderCreated`가 DLQ로 간 경우에만 생긴다 | - |
| `READY` | `CANCELED` | `PaymentCanceled(reason=CANCEL_REQUESTED, canceledAmount=0)` |
| `PROCESSING` | 취소 요청을 저장해 두고 승인 결과가 나오면 이어서 처리 (P-12) | 승인 결과에 따라 |
| `APPROVED` | 토스 취소(`cancelAmount` = 남은 결제 금액, FULL) | 성공 `PaymentCanceled` / 실패 `PaymentCancelFailed` / 모름 없음 |
| `FAILED`, `EXPIRED`, `CANCELED` | 상태를 바꾸지 않음. order가 이미 취소로 가는 중이므로 결과만 알린다 | `PaymentCancelFailed(failCode=PAYMENT_ALREADY_CLOSED)` |

- `FAILED`·`EXPIRED`·`CANCELED`는 그 전에 `PaymentFailed`·`PaymentCanceled`가 먼저 나갔으므로 order는 이미 취소로 끝났고, 이 `PaymentCancelFailed`는 대기 중인 취소 요청과 달라 무시된다.
- `APPROVED`에서 FULL 취소의 환불 금액은 order의 `refundAmount`가 아니라 payment가 아는 남은 금액(`amount - canceled_amount`)으로 한다. 둘이 다르면 로그를 남긴다. order의 금액 계산은 부분 취소(D-5) 때 쓴다.

## 2. 발행 이벤트 (common-event `com.msa.common.event.payment`, 1.8.0부터. P-15에서 로컬 record를 교체)

### 2-1. `PaymentApproved`

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `paymentUuid` | String | ✅ | |
| `orderUuid` | String | ✅ | |
| `approvedAmount` | long | ✅ | 토스 `totalAmount`. order는 `finalPaymentAmount`와 같은지 확인 |
| `method` | String | ✅ | 토스 `method` (예: `카드`, `간편결제`) |
| `approvedAt` | Instant | ✅ | |

### 2-2. `PaymentFailed`

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `paymentUuid` | String | ✅ | |
| `orderUuid` | String | ✅ | |
| `failCode` | String | ✅ | 토스 오류 코드 |
| `failMessage` | String | | 토스 오류 메시지 |
| `failedAt` | Instant | ✅ | |

### 2-3. `PaymentCanceled`

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `paymentUuid` | String | ✅ | |
| `orderUuid` | String | ✅ | |
| `cancelRequestUuid` | String | | `CANCEL_REQUESTED`면 받은 값 그대로, `EXPIRED`면 null |
| `cancelType` | String | ✅ | `FULL` \| `PARTIAL`. `EXPIRED`는 항상 `FULL` |
| `orderItemUuids` | List\<String\> | ✅ | `CANCEL_REQUESTED`면 받은 값 그대로. `EXPIRED`면 빈 배열(주문 전체) |
| `canceledAmount` | long | ✅ | 이번 환불 금액. 결제 전 취소·만료면 0 |
| `reason` | String | ✅ | `EXPIRED` \| `CANCEL_REQUESTED` |
| `canceledAt` | Instant | ✅ | |

### 2-4. `PaymentCancelFailed`

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `paymentUuid` | String | ✅ | |
| `orderUuid` | String | ✅ | |
| `cancelRequestUuid` | String | ✅ | 받은 값 그대로 |
| `failCode` | String | ✅ | 토스 오류 코드, 또는 `PARTIAL_CANCEL_NOT_SUPPORTED` · `PAYMENT_ALREADY_CLOSED` |
| `failMessage` | String | | |
| `failedAt` | Instant | ✅ | |

```json
{
  "eventId": "6f1c2a8e-0000-4000-8000-000000000101",
  "eventType": "PaymentCanceled",
  "aggregateType": "PAYMENT",
  "aggregateUuid": "0193d101-0000-7000-8000-00000000b001",
  "schemaVersion": 1,
  "occurredAt": "2026-12-07T05:15:00Z",
  "payload": {
    "paymentUuid": "0193d101-0000-7000-8000-00000000b001",
    "orderUuid": "0193d001-0000-7000-8000-00000000a001",
    "cancelRequestUuid": null,
    "cancelType": "FULL",
    "orderItemUuids": [],
    "canceledAmount": 0,
    "reason": "EXPIRED",
    "canceledAt": "2026-12-07T05:15:00Z"
  }
}
```

## 3. common-event 추가안 (common-module PR, 요청서 CM-2·CM-3)

> common-module #38/#39로 반영돼 common-event 1.8.0에 배포됐다. 아래는 당시 추가안 기록이다.

| 추가 | 내용 |
|---|---|
| `com.msa.common.event.payment` | `PaymentApprovedEvent`, `PaymentFailedEvent`, `PaymentCanceledEvent`, `PaymentCancelFailedEvent` record (위 필드, `EventPayload` 구현, aggregateType `PAYMENT`, aggregateUuid `paymentUuid`) |
| `PaymentEventType` | `PAYMENT_APPROVED("PaymentApproved")` 등 4개 (`OrderEventType`과 같은 형식) |
| `EventTopics` | `PAYMENT_EVENTS = "payment.events"` |

- 배포 전에는 payment 모듈이 같은 필드의 로컬 record로 개발하고, 배포 후 교체한다 (order의 `orderevent/application/dto/PaymentApprovedEvent`·`PaymentFailedEvent`도 함께 교체).

## 4. 시나리오

```
[정상 결제]
OrderCreated → (READY) → confirm 성공 → PaymentApproved → OrderPaid

[결제창 닫기 후 재시도]
OrderCreated → (READY) → fail(PAY_PROCESS_CANCELED, 이벤트 없음) → confirm 성공 → PaymentApproved

[카드 거절]
OrderCreated → (READY) → confirm 거절 → PaymentFailed → OrderCanceled(PAYMENT_FAILED)

[15분 미결제]
OrderCreated → (READY) → 만료 → PaymentCanceled(EXPIRED) → OrderCanceled(PAYMENT_EXPIRED)

[승인 결과 모름]
OrderCreated → (READY) → confirm 타임아웃 → (PROCESSING, 이벤트 없음) → 보정 → PaymentApproved 또는 PaymentFailed

[결제 후 전체 취소]
… PaymentApproved → OrderCancelRequested(FULL) → 토스 취소 성공 → PaymentCanceled(CANCEL_REQUESTED)
```
