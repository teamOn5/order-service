# payment 모듈 개발 계획 · 이슈 백로그

> order-service 안의 `payment` 모듈(결제) 백로그다. 주문 백로그는 [development_plan.md](development_plan.md)(O-xx)를 본다.
> 2026-12-07 담당 변경으로 order 담당이 결제도 맡는다(#101). 명세는 #103에서 확정했다.

## 운영 규칙

- order 백로그와 같다. 이슈는 미리 만들지 않고, 개발자가 `P-xx 진행`처럼 요청할 때 그 항목 하나만 발행한다.
- 발행하면 표의 `이슈` 칸에 번호를, `상태`를 `진행`으로 바꾼다. PR이 머지되면 `완료`로 바꾼다.
- 상태: `대기`(바로 착수 가능) · `결정 필요`(아래 "결정 필요" 항목을 먼저 정함) · `선행 필요`(타 팀 작업 필요, 로컬 대체 구현 가능) · `보류`(정책 미결정) · `진행` · `완료`
- "결정 필요" 항목과 구현 방식의 기술 선택(락 전략 등)은 추측해서 정하지 않는다. 이슈를 발행할 때 대안을 비교해 개발자에게 묻고, 답을 이슈 본문에 `**결정:**`으로 남긴다.
- 각 이슈는 아래 명세 문서를 기준으로 구현한다. 명세와 다르게 가야 하면 구현 전에 알리고 명세를 같은 PR에서 고친다.

## 확정 사항

| 항목 | 결정 |
|---|---|
| 패키지 | `com.teamon5.livepick.payment`, order와 같은 모듈별 레이어드(`presentation/application/domain/infrastructure`). `port/in`·`port/out` 없음 (#101) |
| order ↔ payment | 같은 서비스 안이어도 Outbox + Kafka 이벤트로만 통신. 서로의 service·repository·entity import 금지, 한 트랜잭션에서 함께 수정 금지 (#101) |
| PG | 토스페이먼츠 (AGENTS.md 4장 `OQ-3`) |
| 결제 단위 | 주문 1건 = 결제 1건 (`payments.order_uuid` 유니크) |
| 이벤트 | 토픽 `payment.events`, aggregateType `PAYMENT`, Kafka key `paymentUuid`, payload에 `orderUuid` 필수 |
| 만료 | READY 15분 만료 판단은 payment가 한다. `PROCESSING`·`UNKNOWN`은 만료시키지 않는다 (AGENTS.md 4-0 5행) |
| UNKNOWN | PG 응답이 불확실하면 어떤 이벤트도 보내지 않고 보정 대상으로 남긴다. 자원 해제 금지 (AGENTS.md 4-0) |
| 비밀값 | 토스 Secret Key는 환경변수로 받는다. 코드·설정·문서에 하드코딩하지 않는다 |
| 스키마 | [payment_db_ddl.sql](payment_db_ddl.sql) (#103) |
| API | [payment_api_spec.md](payment_api_spec.md) (#103) |
| 이벤트 payload | [payment_event_contract.md](payment_event_contract.md) (#103) |
| READY 생성 (D-1) | `OrderCreated`를 받을 때 만든다. 결제 준비 조회 때 아직 없으면 `409 PAYMENT4090`, 프론트가 다시 조회한다 (#103) |
| 토스 연동 (D-2) | 결제위젯 v2. `customerKey` = 계정 UUID. 사용자가 결제창을 닫거나 취소(`PAY_PROCESS_CANCELED`)하면 `READY`를 유지하고 이벤트를 보내지 않는다 (#103) |
| 식별자·경로 (D-3) | 토스 `orderId` = `paymentId`(결제 UUID). `GET /api/v1/payments/orders/{orderId}`, `POST /api/v1/payments/{paymentId}/confirm`, `POST /api/v1/payments/{paymentId}/fail`, `GET /api/v1/payments/{paymentId}` (#103) |
| PG 보정 (D-4) | 1분마다 `UNKNOWN` 거래와 5분 지난 `PROCESSING` 거래를 토스 조회로 확인한다. 다음 확인까지 1분부터 두 배씩 늘려 최대 1시간, 최대 10회(약 5시간)까지 확인하고, 끝내 모르면 error 로그로 운영자 확인을 요청한다. 토스에 반영되지 않았으면 같은 멱등 키로 다시 요청한다 (#148) |

## 결정 필요

| # | 항목 | 관련 |
|---|---|---|
| D-5 | 부분 취소 금액 배분 (AGENTS.md 4-1 미결정, order O-21과 같은 결정) | P-13 |

## 백로그

| 키 | 단계 | 제목 | 내부 선행 | 결정·타 팀 선행 | 상태 | 이슈 |
|---|---|---|---|---|---|---|
| P-00 | 0. 설계 | docs : 결제 DB·API·이벤트 명세 정의 | - | - | 완료 | #103 |
| P-01 | 1. 도메인·영속 | feat : 결제 도메인 모델과 에러 코드 정의 | P-00 | - | 완료 | #107 |
| P-02 | 1. 도메인·영속 | feat : 결제 JPA 엔티티·매퍼·저장소 정의 | P-01 | - | 완료 | #112 |
| P-03 | 2. 이벤트 | feat : 결제 이벤트 Outbox 저장·Kafka 릴레이 | P-02 | CM-2·3 (로컬 payload로 선행) | 완료 | #116 |
| P-04 | 2. 이벤트 | feat : OrderCreated 수신과 결제 대기(READY) 생성 | P-02 | - | 완료 | #120 |
| P-05 | 3. 결제 | feat : 결제 준비 조회 API | P-04 | - | 완료 | #123 |
| P-06 | 3. 결제 | feat : 토스페이먼츠 클라이언트 (승인·취소·조회) | P-01 | - | 완료 | #125 |
| P-07 | 3. 결제 | feat : 결제 승인 API | P-03·05·06 | - | 완료 | #128 |
| P-08 | 3. 결제 | feat : 결제 실패 처리 API | P-03·05 | - | 완료 | #132 |
| P-09 | 3. 결제 | feat : 결제 조회 API | P-07 | - | 완료 | #135 |
| P-10 | 4. 만료 | feat : 미결제 15분 만료 스케줄러 | P-03·04 | - | 완료 | #137 |
| P-11 | 5. 취소 | feat : 주문 취소 요청 처리 (READY 취소·전체 환불) | P-03·04·06 | - | 완료 | #140 |
| P-12 | 5. 취소 | feat : 결제 승인과 취소 요청이 겹칠 때 환불 이어 처리 | P-07·11 | - | 완료 | #144 |
| P-13 | 5. 취소 | feat : 부분 환불 (정책 확정 후) | P-11 | D-5 | 보류 (4-1 부분 취소 정책) | - |
| P-14 | 6. 보정 | feat : PG UNKNOWN 보정 스케줄러 | P-07·11 | D-4 | 완료 | #148 |
| P-15 | 7. 연동·운영 | refactor : common-event 결제 이벤트로 전환 | P-03 | CM-2·3 배포 (common-event 1.8.0) | 완료 | #212 |
| P-16 | 7. 연동·운영 | chore : Gateway 결제 API 라우팅 | P-05 | gateway 담당 (GW-1) | 완료 | teamOn5/gateway-server#15 |

권장 착수 순서: 1단계(P-01·02) → 2단계 이벤트(P-03·04) → 3단계 결제(P-05·06 → P-07·08 → P-09) → 4단계 만료(P-10) → 5단계 취소(P-11·12) → 6단계 보정(P-14). P-06은 P-01 뒤 언제든 진행할 수 있다.

order 쪽 연결
- O-18(결제 취소·환불 결과 처리)은 P-10·P-11 뒤에 진행한다.
- 결제 흐름 전체(주문 생성 → 결제 → `PAID`)는 P-07이 끝나면 로컬에서 처음으로 이어진다.

## 이슈 초안

### P-00 · docs : 결제 DB·API·이벤트 명세 정의

#103. 결제 DDL(`payment_db_ddl.sql`), API 명세(`payment_api_spec.md`), 이벤트 계약(`payment_event_contract.md`)을 확정하고 이 백로그를 순서대로 다시 나눴다.

### P-01 · feat : 결제 도메인 모델과 에러 코드 정의

#### summary
결제와 결제 거래의 도메인 모델, 상태 전이 규칙, 에러 코드를 만든다. (order O-04에 해당)

#### changes
- `payment/domain/enums`: `PaymentStatus`(7개), `PaymentTransactionType`(`APPROVE`·`CANCEL`), `PaymentTransactionStatus`(`PROCESSING`·`UNKNOWN`·`SUCCEEDED`·`FAILED`)
- `payment/domain/model/Payment`: `create`(OrderCreated 값으로 `READY`, `expiresAt = orderedAt + 15분`)·`restore`, 상태 전이
  - `startApproval`(READY·만료 전 → PROCESSING, paymentKey 저장), `approve`, `fail`, `expire`, `cancelBeforePayment`, `refund`(FULL)
  - 금액 검증(`amount` 일치), 본인 확인(`accountUuid`), 허용되지 않은 전이는 `BusinessException`
- `payment/domain/model/PaymentTransaction`: 승인·취소 거래 1회, `succeed`·`fail`·`markUnknown`
- `payment/domain/exception/PaymentErrorCode`: payment_api_spec.md 3장 6개
- 단위 테스트: 상태 전이 표(허용·거부 전부), 만료 시각 경계, `ErrorCodeValidator`

#### background
- 상태 전이표는 payment_api_spec.md 0장. `PARTIALLY_CANCELED` 전이는 D-5 전까지 만들지 않는다.
- 이슈 발행 때 물을 것: 시각 타입(order와 같은 `LocalDateTime` / `Instant`), 결제·거래를 한 애그리거트로 묶을지.

### P-02 · feat : 결제 JPA 엔티티·매퍼·저장소 정의

#### summary
`payments`, `payment_transactions` 테이블의 JPA 엔티티와 저장소를 만든다. (order O-05·O-07에 해당)

#### changes
- `payment/infrastructure/mysql/{entity,mapper,repository}`, `payment/infrastructure/repository/*RepositoryImpl`
- `payment/domain/repository`: `save`, `findByPaymentUuid`, `findByOrderUuid` 등 다음 이슈에서 바로 쓰는 조회만
- `MySqlIntegrationTest`와 `docker-compose-local.yml` MySQL 초기화에 `docs/payment_db_ddl.sql` 추가 (`ddl-auto=validate` 통과)
- 저장소 통합 테스트(유니크·CHECK 제약 포함), 같은 결제를 동시에 바꿀 때 한쪽만 반영되는 동시성 테스트

#### background
- 이슈 발행 때 물을 것: 동시성 제어 방식(`@Version` 낙관적 락 / 전이별 조건부 UPDATE).

### P-03 · feat : 결제 이벤트 Outbox 저장·Kafka 릴레이

#### summary
결제 결과 이벤트 4종을 `payment_outbox`에 저장하고 `payment.events`로 보낸다. (order O-15에 해당)

#### changes
- 로컬 payload record 4종(`PaymentApproved`·`PaymentFailed`·`PaymentCanceled`·`PaymentCancelFailed`), 필드는 payment_event_contract.md 2장
- `payment_outbox` 모델·엔티티·저장소, 저장 서비스(`MANDATORY` 트랜잭션)
- 릴레이 스케줄러(여러 인스턴스 중복 실행 방지, 재시도 백오프), `payment.outbox.relay.*` 설정
- 테스트: 저장·릴레이 성공·실패 재시도, 동시 릴레이 시 한 번만 발행

#### background
- common-event `payment` 패키지(CM-2·3)가 배포되기 전이라 로컬 record로 먼저 만든다. 전환은 P-15.
- 이슈 발행 때 물을 것: orderevent 릴레이 코드와 공유할지, payment에 따로 둘지(모듈 경계).

### P-04 · feat : OrderCreated 수신과 결제 대기(READY) 생성

#### summary
`order.events`의 `OrderCreated`를 받아 결제를 `READY`로 만든다. (order O-16에 해당)

#### changes
- `order.events` Consumer (group `payment`), 다른 eventType은 건너뜀
- `payment_processed_events` 모델·엔티티·저장소, eventId 멱등 처리
- `READY` 생성 규칙은 payment_event_contract.md 1-1 (`orderedAt + 15분`, 같은 주문 중복은 `order_uuid` 유니크로 무시)
- 테스트: 생성, 같은 이벤트 중복, 같은 주문 다른 eventId 중복, 동시 수신

### P-05 · feat : 결제 준비 조회 API

#### summary
`GET /api/v1/payments/orders/{orderId}`. 결제위젯에 넘길 값을 준다. (payment_api_spec.md 2-1)

#### changes
- `PaymentController`, 응답 DTO, 결제가 없으면 `409 PAYMENT4090`, 다른 사람 결제는 `404 PAYMENT4040`
- `http/payment.http`, 컨트롤러·서비스 테스트

### P-06 · feat : 토스페이먼츠 클라이언트 (승인·취소·조회)

#### summary
토스페이먼츠 승인·취소·조회 API를 호출하는 클라이언트를 만든다.

#### changes
- `payment/application/client/PaymentGatewayClient`와 토스 구현(Basic 인증, `TOSS_PAYMENTS_SECRET_KEY` 환경변수, `Idempotency-Key` 헤더)
- 결과를 성공·실패(결제 거절)·모름(`UNKNOWN`)으로 나눔. 토스 오류 코드 분류 표를 payment_api_spec.md에 추가
- `local` 프로필 대체 구현, `.env.example` 항목 추가
- 테스트: 응답 매핑, 타임아웃·5xx·설정 오류가 `UNKNOWN`으로 가는지

#### background
- 이슈 발행 때 물을 것: HTTP 클라이언트(`RestClient` / OpenFeign), 타임아웃 값.

### P-07 · feat : 결제 승인 API

#### summary
`POST /api/v1/payments/{paymentId}/confirm`. 금액을 검증하고 토스 승인을 요청한다. (payment_api_spec.md 2-2)

#### changes
- 본인·금액 확인 → `READY`→`PROCESSING` + 승인 거래 저장(트랜잭션 1) → 토스 호출(트랜잭션 밖) → 결과 반영 + Outbox(트랜잭션 2)
- 응답 `200`(승인, 같은 paymentKey 재요청) / `202`(모름) / `402`·`409`
- 테스트: 정상, 금액 불일치, 만료 경계, 거절, 모름, 재요청
- 동시성 테스트: 승인 연타, 승인과 만료 경합

### P-08 · feat : 결제 실패 처리 API

#### summary
`POST /api/v1/payments/{paymentId}/fail`. 결제위젯 실패 리다이렉트를 처리한다. (payment_api_spec.md 2-3)

#### changes
- `PAY_PROCESS_CANCELED`는 `READY` 유지, 이벤트 없음
- 그 밖의 코드는 `READY`일 때만 `FAILED` + `PaymentFailed`. `READY`가 아니면 현재 상태만 돌려줌
- 동시성 테스트: 실패와 승인 시작 경합

### P-09 · feat : 결제 조회 API

#### summary
`GET /api/v1/payments/{paymentId}`. 결제 상태, 결제수단, 영수증, 환불 금액을 본다. (payment_api_spec.md 2-4)

### P-10 · feat : 미결제 15분 만료 스케줄러

#### summary
`READY`로 `expires_at`이 지난 결제를 `EXPIRED`로 바꾸고 `PaymentCanceled(reason=EXPIRED)`를 보낸다.

#### changes
- 스케줄러: `status = READY AND expires_at <= now` 조회 → 건별 전이 + Outbox
- `PROCESSING` 결제는 만료시키지 않음
- 동시성 테스트: 만료와 승인 시작 경합 시 한쪽만 반영, 여러 인스턴스 동시 실행

#### background
- order O-18이 이 이벤트를 받아 `CANCELED` + `OrderCanceled(PAYMENT_EXPIRED)`로 재고·쿠폰을 푼다.

### P-11 · feat : 주문 취소 요청 처리 (READY 취소·전체 환불)

#### summary
`OrderCancelRequested`를 받아 결제 상태별로 처리한다. (payment_event_contract.md 1-2)

#### changes
- `READY` → `CANCELED` + `PaymentCanceled(canceledAmount=0)`
- `APPROVED` → 취소 거래 저장 → 토스 취소(남은 금액) → `CANCELED` + `PaymentCanceled` / `PaymentCancelFailed` / `UNKNOWN`
- 끝난 결제는 `PaymentCancelFailed(PAYMENT_ALREADY_CLOSED)`, `PARTIAL`은 `PaymentCancelFailed(PARTIAL_CANCEL_NOT_SUPPORTED)`
- 같은 `cancelRequestUuid` 중복은 `payment_transactions` 유니크로 막음
- 동시성 테스트: 취소와 만료 경합, 같은 취소 요청 중복 수신

#### background
- `PROCESSING` 결제에 온 취소 요청은 P-12에서 처리한다. 이 이슈에서는 재시도 예외로 둔다.

### P-12 · feat : 결제 승인과 취소 요청이 겹칠 때 환불 이어 처리

#### summary
승인 중(`PROCESSING`)에 받은 취소 요청을 저장해 두고, 승인이 끝나면 이어서 처리한다.

#### changes
- 승인 성공 → 이어서 환불, 승인 실패 → 실패 이벤트만 (주문은 그것으로 취소됨)
- 시나리오: order_event_contract.md 4장 "결제 중 취소가 겹침"

#### background
- 이슈 발행 때 물을 것: 대기 중인 취소 요청을 어디에 저장할지(전용 테이블 / 거래 행 / 재시도 예외로 Kafka 재전달).

### P-13 · feat : 부분 환불 (정책 확정 후)

D-5(AGENTS.md 4-1) 확정 후 `PARTIAL` 취소, `PARTIALLY_CANCELED` 전이, `canceled_amount` 누적을 구현한다. order O-21과 같이 진행한다.

### P-14 · feat : PG UNKNOWN 보정 스케줄러

#### summary
`UNKNOWN` 거래를 토스 조회 API로 다시 확인해 결과를 확정하고 이벤트를 보낸다.

#### changes
- 스케줄러: `UNKNOWN` 거래와 일정 시간이 지난 `PROCESSING` 승인 거래(P-07에서 결과 저장에 실패한 경우) 조회 → 토스 조회 → 승인·실패·취소 확정 + 이벤트
- 끝내 확인되지 않으면 알림 (D-4)

### P-15 · refactor : common-event 결제 이벤트로 전환

#### summary
common-event에 `payment` 패키지가 배포되면 로컬 payload를 common-event 클래스로 바꾼다. (order #99와 같은 방식)

#### changes
- common-module PR: `com.msa.common.event.payment` record 4종, `PaymentEventType`, `EventTopics.PAYMENT_EVENTS` (payment_event_contract.md 3장) — common-module #38/#39, common-event 1.8.0 배포 완료
- payment의 로컬 record와 order `orderevent/application/dto`의 `PaymentApprovedEvent`·`PaymentFailedEvent`를 common-event 클래스로 교체

### P-16 · chore : Gateway 결제 API 라우팅

#### summary
gateway-server에 결제 API 라우트를 추가한다. (gateway-server 저장소 작업, 요청서 GW-1)

#### changes
- `/api/v1/payments/**` → `lb://order-service`
