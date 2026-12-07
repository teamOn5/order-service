# payment 모듈 개발 계획 · 이슈 백로그

> order-service 안의 `payment` 모듈(결제) 백로그다. 주문 백로그는 [development_plan.md](development_plan.md)(O-xx)를 본다.
> 2026-12-07 담당 변경으로 order 담당이 결제도 맡는다(#101).

## 운영 규칙

- order 백로그와 같다. 이슈는 미리 만들지 않고, 개발자가 `P-xx 진행`처럼 요청할 때 그 항목 하나만 발행한다.
- 발행하면 표의 `이슈` 칸에 번호를, `상태`를 `진행`으로 바꾼다. PR이 머지되면 `완료`로 바꾼다.
- 상태: `대기`(바로 착수 가능) · `결정 필요`(아래 "결정 필요" 항목을 먼저 정함) · `선행 필요`(타 팀 작업 필요) · `보류`(정책 미결정) · `진행` · `완료`
- "결정 필요" 항목은 추측해서 구현하지 않는다. 이슈를 발행할 때 대안을 비교해 개발자에게 묻고, 답을 이슈 본문에 `**결정:**`으로 남긴다.

## 확정 사항

| 항목 | 결정 |
|---|---|
| 패키지 | `com.teamon5.livepick.payment`, order와 같은 모듈별 레이어드(`presentation/application/domain/infrastructure`). `port/in`·`port/out` 없음 (#101) |
| order ↔ payment | 같은 서비스 안이어도 Outbox + Kafka 이벤트로만 통신. 서로의 service·repository·entity import 금지, 한 트랜잭션에서 함께 수정 금지 (#101) |
| PG | 토스페이먼츠 (AGENTS.md 4장 `OQ-3`) |
| 결제 단위 | 주문 1건 = 결제 1건 (`payments.order_uuid` 유니크) |
| 이벤트 | 토픽 `payment.events`, aggregateType `PAYMENT`, Kafka key `paymentUuid`, payload에 `orderUuid` 필수. 필드는 [order_event_contract.md](order_event_contract.md) 3-1 |
| 만료 | READY 15분 만료 판단은 payment가 한다. `PROCESSING`·`UNKNOWN`은 만료시키지 않는다 (AGENTS.md 4-0 5행) |
| UNKNOWN | PG 응답이 불확실하면 어떤 이벤트도 보내지 않고 보정 대상으로 남긴다. 자원 해제 금지 (AGENTS.md 4-0) |
| 비밀값 | 토스 Secret Key는 환경변수로 받는다. 코드·설정·문서에 하드코딩하지 않는다 |
| 스키마 | [payment_db_ddl.sql](payment_db_ddl.sql) (#103) |
| API | [payment_api_spec.md](payment_api_spec.md) (#103) |
| 이벤트 | [payment_event_contract.md](payment_event_contract.md) (#103) |
| READY 생성 (D-1) | `OrderCreated`를 받을 때 만든다. 결제 준비 조회 때 아직 없으면 `409 PAYMENT4090`, 프론트가 다시 조회한다 (#103) |
| 토스 연동 (D-2) | 결제위젯 v2. `customerKey` = 계정 UUID. 사용자가 결제창을 닫거나 취소(`PAY_PROCESS_CANCELED`)하면 `READY`를 유지하고 이벤트를 보내지 않는다 (#103) |
| 식별자·경로 (D-3) | 토스 `orderId` = `paymentId`(결제 UUID). `GET /api/v1/payments/orders/{orderId}`, `POST /api/v1/payments/{paymentId}/confirm`, `POST /api/v1/payments/{paymentId}/fail`, `GET /api/v1/payments/{paymentId}` (#103) |

## 결정 필요

| # | 항목 | 관련 |
|---|---|---|
| D-4 | PG `UNKNOWN` 보정 주기와 최대 재조회 횟수, 끝내 모를 때의 처리 | P-10 |
| D-5 | 부분 취소 금액 배분 (AGENTS.md 4-1 미결정, order O-21과 같은 결정) | P-08 이후 |

## 백로그

| 키 | 단계 | 제목 | 내부 선행 | 결정·타 팀 선행 | 상태 | 이슈 |
|---|---|---|---|---|---|---|
| P-00 | 0. 설계 | docs : 결제 DB·API·이벤트 명세 정의 | - | - | 진행 | #103 |
| P-01 | 1. 기반 | chore : payment 모듈 패키지·DDL·에러 코드 | - | - | 대기 | - |
| P-02 | 1. 기반 | feat : 결제 이벤트 payload와 Outbox 릴레이 | P-01 | common-module(payment 패키지) | 대기 | - |
| P-03 | 2. 결제 개시 | feat : OrderCreated 수신과 결제 대기(READY) 생성 | P-01·02 | - | 대기 | - |
| P-04 | 3. 승인 | feat : 토스페이먼츠 클라이언트 (승인·취소·조회) | P-01 | - | 대기 | - |
| P-05 | 3. 승인 | feat : 결제 승인 API | P-03·04 | - | 대기 | - |
| P-06 | 3. 승인 | feat : 결제 실패 처리 API | P-03 | - | 대기 | - |
| P-07 | 4. 만료 | feat : 미결제 15분 만료 | P-03 | - | 대기 | - |
| P-08 | 5. 취소 | feat : OrderCancelRequested 처리 (READY 취소·전체 환불) | P-04·05 | - | 대기 | - |
| P-09 | 5. 취소 | feat : 결제 승인과 취소 요청이 겹칠 때 환불 이어 처리 | P-05·08 | - | 대기 | - |
| P-10 | 6. 보정 | feat : PG UNKNOWN 보정 | P-04·05 | D-4 | 결정 필요 | - |
| P-11 | 7. 조회 | feat : 결제 조회 API | P-05 | - | 대기 | - |
| P-12 | 7. 연동·운영 | chore : Gateway 결제 API 라우팅 | P-05 | gateway 담당 | 선행 필요 | - |

order 쪽 연결: O-18(결제 취소·환불 결과 처리)은 P-07·P-08 뒤에 진행한다.

## 이슈 초안

### P-01 · chore : payment 모듈 패키지·DDL·에러 코드

#### summary
payment 모듈의 테이블과 기본 구조를 만든다.

#### changes
- `docs/payment_db_ddl.sql`(#103 확정) 기준: `payments`, `payment_transactions`, `payment_outbox`, `payment_processed_events`
- 엔티티·매퍼·저장소 (order 모듈과 같은 구조), `PaymentErrorCode` (`PAYMENT4000` 형식)
- Testcontainers 초기화 스크립트와 `docker-compose-local.yml` MySQL 초기화에 결제 DDL 추가, 저장소 통합 테스트
- 에러 코드는 payment_api_spec.md 3장

#### background
- 결제 상태: `READY | PROCESSING | APPROVED | FAILED | EXPIRED | PARTIALLY_CANCELED | CANCELED`
- order 테이블과 FK·JOIN 없이 `order_uuid`로만 참조한다.

### P-02 · feat : 결제 이벤트 payload와 Outbox 릴레이

#### summary
`PaymentApproved`, `PaymentFailed`, `PaymentCanceled`, `PaymentCancelFailed`를 `payment_outbox`에 저장하고 `payment.events`로 발행한다.

#### changes
- common-event에 `payment` 패키지와 `EventTopics.PAYMENT_EVENTS` 추가 (common-module PR, 요청서 CM-2·CM-3)
- 배포 후 order의 로컬 `PaymentApprovedEvent`·`PaymentFailedEvent`를 common-event 클래스로 교체
- `payment_outbox` 저장(`MANDATORY` 트랜잭션)과 릴레이 (order Outbox 릴레이와 같은 방식)

#### background
- 필드는 order_event_contract.md 3-1을 따른다. `PaymentCanceled`·`PaymentCancelFailed`는 `cancelRequestUuid`를 그대로 돌려준다(만료면 null).

### P-03 · feat : OrderCreated 수신과 결제 대기(READY) 생성

#### summary
`order.events`의 `OrderCreated`를 받아 결제 건을 `READY`로 만든다.

#### changes
- `order.events` Consumer (group `payment`), `payment_processed_events`로 멱등 처리
- `READY` 생성: `amount = finalPaymentAmount`, `order_name = orderName`, `expires_at = orderedAt + 15분`, `payment_uuid` 발급(토스 `orderId`)
- 같은 주문 중복 수신은 `order_uuid` 유니크로 막는다.

#### background
- D-1 결정(#103): `OrderCreated` 수신 시 생성. 처리 규칙은 payment_event_contract.md 1-1

### P-04 · feat : 토스페이먼츠 클라이언트 (승인·취소·조회)

#### summary
토스페이먼츠 결제 승인·취소·조회 API를 호출하는 클라이언트를 만든다.

#### changes
- `application/client/PaymentGatewayClient`와 토스 구현(Basic 인증, Secret Key는 환경변수)
- 타임아웃·네트워크 오류는 `UNKNOWN`으로 구분, 멱등 키(`Idempotency-Key`) 전달
- `local` 프로필 대체 구현

#### background
- D-2 결정(#103): 결제위젯 v2, 결제위젯 시크릿 키(`TOSS_PAYMENTS_SECRET_KEY`)
- 토스 오류 코드를 결제 실패(`FAILED`)와 결과 모름(`UNKNOWN`)으로 나누는 표를 이 이슈에서 확정한다

### P-05 · feat : 결제 승인 API

#### summary
`POST /api/v1/payments/{paymentId}/confirm`. 결제위젯 성공 리다이렉트 값을 받아 금액을 검증하고 토스 승인을 요청한다. (payment_api_spec.md 2-2)

#### changes
- 요청 금액과 `payments.amount` 비교, 본인 결제(`account_uuid`) 확인
- `READY` → `PROCESSING` → 승인 성공 `APPROVED` + `PaymentApproved` / 실패 `FAILED` + `PaymentFailed` / 불확실 `UNKNOWN` 유지
- `payment_transactions`에 거래 1행
- 동시성 테스트: 승인 연타, 승인과 만료 경합

### P-06 · feat : 결제 실패 처리 API

#### summary
`POST /api/v1/payments/{paymentId}/fail`. 결제위젯 실패 리다이렉트를 받아 결제를 실패로 끝내고 `PaymentFailed`를 발행한다. (payment_api_spec.md 2-3)

#### changes
- `PAY_PROCESS_CANCELED`(사용자 취소)는 `READY` 유지, 이벤트 없음 (#103 결정)
- 그 밖의 코드는 `READY`인 결제만 `FAILED` + `PaymentFailed(failCode, failMessage)`
- 이미 끝난 결제에 대한 실패 요청은 상태를 바꾸지 않는다.

### P-07 · feat : 미결제 15분 만료

#### summary
`READY`로 15분이 지난 결제를 만료시키고 `PaymentCanceled(reason=EXPIRED)`를 발행한다.

#### changes
- 스케줄러: `status = READY AND expires_at <= now` 조회 후 조건부 UPDATE로 `EXPIRED`
- `PROCESSING`·`UNKNOWN`은 만료시키지 않는다.
- 동시성 테스트: 만료와 승인 경합 시 한쪽만 반영

#### background
- order O-18이 이 이벤트를 받아 `CANCELED` + `OrderCanceled(PAYMENT_EXPIRED)`로 재고·쿠폰을 푼다.

### P-08 · feat : OrderCancelRequested 처리 (READY 취소·전체 환불)

#### summary
`OrderCancelRequested`를 받아 결제 전이면 `READY`를 취소하고, 결제 후면 토스 환불을 요청한다.

#### changes
- 결제 전: `READY` → `CANCELED` + `PaymentCanceled(reason=CANCEL_REQUESTED, canceledAmount=0)`
- 결제 후: 토스 취소(`refundAmount`) → 성공 `CANCELED` + `PaymentCanceled` / 실패 `PaymentCancelFailed` / 불확실 `UNKNOWN`
- 결과 이벤트에 `cancelRequestUuid`를 그대로 돌려준다.
- 부분 취소(`cancelType=PARTIAL`)는 D-5 결정 전까지 처리하지 않는다.

### P-09 · feat : 결제 승인과 취소 요청이 겹칠 때 환불 이어 처리

#### summary
결제 전 취소 요청을 받은 뒤 승인이 먼저 끝난 경우, 승인 직후 대기 중인 취소 요청을 환불로 이어서 처리한다.

#### changes
- 취소 요청을 받았을 때 결제가 `PROCESSING`이면 요청을 저장해 두고, 승인 결과가 나오면 이어서 처리
- 시나리오: order_event_contract.md 4장 "결제 중 취소가 겹침"

### P-10 · feat : PG UNKNOWN 보정

#### summary
`UNKNOWN` 거래를 토스 조회 API로 다시 확인해 결과 이벤트를 발행한다.

#### changes
- 스케줄러로 `UNKNOWN` 거래 조회 → 토스 조회 결과에 따라 승인·실패·취소 확정
- 끝내 확인되지 않으면 알림 (D-4)

### P-11 · feat : 결제 조회 API

#### summary
구매자가 결제 상태와 영수증을 확인한다. 결제 준비 조회(`GET /api/v1/payments/orders/{orderId}`)와 결제 조회(`GET /api/v1/payments/{paymentId}`). (payment_api_spec.md 2-1·2-4)

#### changes
- 본인 결제만 조회, 결제수단·승인 시각·영수증 URL·취소 금액

### P-12 · chore : Gateway 결제 API 라우팅

#### summary
gateway-server에 결제 API 라우트를 추가한다. (gateway-server 저장소 작업, 요청서 GW-1)

#### changes
- `/api/v1/payments/**` → `lb://order-service`
