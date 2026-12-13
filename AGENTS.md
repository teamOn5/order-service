# TeamOn5 Order-Service 에이전트 개발 규칙 (`AGENTS.md`)

이 문서는 `teamOn5/order-service`(주문·결제 서비스) 개발 시 AI Agent와 개발자가 준수해야 하는 아키텍처, 인프라, 도메인 정책 및 협업 규칙입니다.

---

## 1. 서비스 등록, 라우팅 및 인프라 규칙
- **서비스 ID & 포트:** `spring.application.name`은 Gateway 표준 소문자 ID인 **`order-service`**와 일치시킨다. (컨테이너 포트 `8080`, EC2 호스트 매핑 `8083:8080`)
- **Gateway & Reverse Proxy:**
  - 라우팅은 **live-service·coupon-service와 같은 경로 직접 라우팅**을 따른다. Gateway가 외부 API 경로를 그대로 `lb://order-service`로 보내고 prefix를 제거하지 않는다. 서비스 ID prefix(`/order-service/**`) 라우트는 쓰지 않는다.

    | 구분 | 경로 | Controller 예 |
    |---|---|---|
    | 구매자 | `/api/v1/orders/**` | `OrderController` |
    | 판매자 | `/api/v1/seller/shops/{shopId}/orders/**` | `SellerOrderController` |
    | 내부(서비스 간) | `/internal/orders/**` | `InternalOrderController` |
    | 결제 | `/api/v1/payments/**` | `PaymentController` (경로 세부는 결제 백로그에서 확정) |

  - 내부 API(`/internal/orders/**`)는 Gateway 라우트에 넣지 않으므로 외부에 노출되지 않는다. 내부 API 경로는 live·coupon의 `/internal/v1/**`와 달리 **버전 없이 `/internal/{리소스}/**`** 를 쓴다.
  - `application.yaml`의 `server.forward-headers-strategy: framework`를 유지하고, `OpenApiConfig` 등에서 OpenAPI `servers` URL을 `/`로 강제 덮어쓰지 않는다.
  - springdoc api-docs 경로는 **`/api/order/v3/api-docs`** 를 쓴다. Gateway 통합 Swagger(`GatewayServiceCatalog`)가 이 경로로 order-service 문서를 가져온다.
- **리소스 제한 (EC2 `t3.medium` 4GB RAM 공유):**
  - 컨테이너 메모리 제한 `384MB` 이하, JVM `-Xms128m -Xmx256m -XX:+UseG1GC` 기준으로 동작한다.
  - 실제로 사용하지 않는 무거운 스타터(예: `spring-boot-starter-data-mongodb`)는 `build.gradle`에 남기지 않는다.
- **모니터링:** Actuator `health`, `info`, `prometheus` 노출(`management.endpoints.web.exposure.include`) 및 `eureka.instance.prefer-ip-address: true`를 유지한다.
- **DB 스키마 & 보안:**
  - MySQL **`order_db`** 스키마만 사용하며, 타 서비스 DB(`user_db`, `product_db`, `shop_db` 등)에 직접 접속하거나 조인하지 않는다.
  - 서버 IP, DB 비밀번호, JWT Secret, TossPayments Secret Key, GitHub Token 등을 코드·설정·문서에 하드코딩하지 않는다.
  - `build.gradle`의 `maven.pkg.github.com/teamon5/common-module` 저장소 및 `.github/workflows/*.yml`의 `permissions.packages: read`를 유지한다.

---

## 2. 아키텍처 & 패키지 구조 (모듈별 레이어드 아키텍처)
- order·payment 모듈은 `live-service`, `coupon-service`와 같은 **모듈별 레이어드 아키텍처**를 따른다. 기능을 모듈(최상위 패키지)로 나누고, 각 모듈 안을 `presentation → application → domain` 레이어로 나눈다. 헥사고날(`port/in`, `port/out`)로 만들지 않는다.
- **모듈:**
  ```text
  com.teamon5.livepick
  ├── order              # 주문 루트: 생성·조회·상태 전이(결제·취소·배송). orders, order_shops, order_items
  ├── ordercoupon        # 주문 적용 쿠폰과 coupon-service 예약·확정·해제 연동. order_coupons
  ├── ordercompensation  # 동기 원복 실패 기록과 재시도. order_compensations
  ├── orderevent         # Outbox 저장·Kafka 릴레이, 수신 이벤트 멱등 처리. order_outbox, order_processed_events
  └── payment            # 결제: 토스페이먼츠 승인·취소·만료, payment.events 발행. payments, payment_transactions, payment_outbox, payment_processed_events
  ```
- **payment 모듈 구조:** order와 같은 담당이 개발하며, 아래 모듈 내부 구조와 레이어 규칙을 그대로 따른다. (이전 payment 담당의 헥사고날 결정은 담당 변경과 함께 폐기, #101) Outbox·멱등 처리는 payment 모듈 안에 따로 둔다(`payment_outbox`, `payment_processed_events`).
- **모듈 내부 구조:**
  ```text
  {모듈}
  ├── presentation
  │   ├── controller        # 사용자 / 판매자(Seller…) / 내부(Internal…) Controller 분리
  │   │   └── docs          # Swagger 문서 인터페이스 ({이름}ControllerDocs)
  │   └── dto
  ├── application
  │   ├── service           # {이름}Service 인터페이스 + {이름}ServiceImpl (트랜잭션 경계)
  │   ├── facade            # Service 3개 이상 조합 (예: OrderCreateFacade)
  │   ├── client            # 외부 서비스 포트 (StockClient, CouponClient, ProductClient …)
  │   └── dto
  ├── domain
  │   ├── model             # 엔티티·VO, 상태 전이(markPaid, requestCancel, cancel …)와 금액 불변식
  │   ├── enums
  │   ├── exception         # OrderErrorCode 등
  │   └── repository        # 저장소 인터페이스
  └── infrastructure
      ├── repository        # domain/repository 구현체 ({이름}RepositoryImpl)
      ├── mysql             # JPA Entity, Spring Data 리포지토리, 매퍼
      ├── client            # FeignClient와 application/client 구현 어댑터
      └── messaging         # Kafka Producer / Consumer
  ```
- **레이어 규칙:** Service는 `domain/repository` 인터페이스에만 의존하고 JPA Entity·Spring Data 리포지토리를 직접 참조하지 않는다. `domain`은 프레임워크에 의존하지 않는다. JPA 연관관계(`@ManyToOne`, `@OneToMany`)를 쓰지 않고 ID로 참조한다. 다른 모듈 데이터는 그 모듈의 Service 인터페이스로만 가져온다. 엔티티는 `@Builder` 없이 정적 팩토리(`create`, 복원 `restore`)로 만든다.
- **`order` ↔ `payment` 모듈 경계:**
  - 한 서비스(`order-service`) 안의 패키지로만 나누지만, 서로 다른 서비스처럼 다룬다.
  - `order`는 `payment`의 `service`·`repository`·`entity`를 import하지 않으며, 그 반대도 마찬가지다. 두 모듈의 테이블을 JPA 연관관계로 묶거나 한 트랜잭션에서 함께 수정하지 않는다.
  - **테이블 소유**: `payments`, `payment_transactions`, `payment_outbox`, `payment_processed_events`는 payment 모듈만 읽고 쓴다. order 모듈 코드에서 결제 테이블·엔티티를 다루지 않는다. 결제 DDL은 `docs/payment_db_ddl.sql`이다.
  - 모듈 간 통신은 **Outbox + Kafka 이벤트로만** 한다. (`order` → `order_outbox`, `payment` → `payment_outbox`) 같은 서비스라도 Spring 내부 이벤트나 직접 메서드 호출을 쓰지 않는다.
  - 공유가 필요한 것은 이벤트 페이로드(DTO)뿐이며, `common-event`의 `EventEnvelope`로 감싼다.
- **계층 책임 분리:**
  - `Controller`에 비즈니스 로직, 금액 계산, `@Transactional` 경계를 두지 않는다.
  - 서비스 간 HTTP 호출은 `FeignClient`로 대상 서비스의 `/internal/**` 컨트롤러를 호출하며(팀 표준, `/api/v1` 버저닝을 붙이지 않음 · 예: user-service `/internal/profiles`), 공통 `ApiResponse` 규격과 에러 코드를 그대로 전파한다.
  - `order-service`가 제공하는 내부 API도 `/internal/orders/**` 형태로 만든다.

---

## 3. 공통 모듈 & API 컨벤션
- `common-core`, `common-web`, `common-monitoring`을 사용한다.
- **공통 응답 & 예외:**
  - 응답은 `ApiResponse<T>` / `ApiResponses`를 사용하고, 예외는 `BusinessException`을 사용한다.
  - `common-web`의 `GlobalExceptionHandler`를 사용하며, 서비스 내부에 중복 `@RestControllerAdvice`를 만들지 않는다.
  - `OrderErrorCode`, `PaymentErrorCode` 상수는 `UPPER_SNAKE_CASE`, `code()` 문자열은 `^[A-Z]+\d{4}$` 형식(예: `ORDER4040`, `PAYMENT4000`)을 따르며 `ErrorCodeValidator`로 검증한다.
- **API 규칙:** `/api/v1/…` 버저닝, RESTful 설계, 판매자(`/api/v1/seller/**`)/관리자(`/api/v1/manager/**`) 분리, 페이지네이션 `page=0` 시작 · 기본 크기 `20`(`PageConstants` / `CursorResult`).
- **인증·인가:** Gateway가 JWT를 검증한 뒤 주입하는 헤더로 `SecurityContext` 및 리소스 소유권을 검증한다. (일반 요청마다 `user-service`에 Feign 호출하지 않음)
  - `X-Account-Id`: 사용자 식별자(액세스 토큰 `sub`). 주문 소유자 키로 사용한다.
  - `X-Internal-Token`: Gateway 경유 요청임을 증명하는 토큰.
  - `X-User-Role`: `MEMBER`/`SELLER`/`MANAGER`. Gateway가 액세스 토큰의 역할로 넣는다.
  - 헤더 검증은 common-auth로 한다. `X-Internal-Token` 서명 확인과 경로별 로그인·역할 규칙은 `application.yaml`의 `common.auth`에 둔다. ([convention.md](docs/convention.md#인증-헤더))
  - 클라이언트가 직접 보낸 같은 이름의 헤더는 Gateway가 제거한 뒤 다시 넣으므로, 서비스는 이 헤더를 신뢰하되 Gateway를 거치지 않은 직접 호출은 허용하지 않는다.

---

## 4. `order-service` 확정 비즈니스 정책 (`OQ-1` ~ `OQ-6`)
- **배송지 (`OQ-1`):** 주소록 CRUD는 `user-service` 소유다. `order-service`는 `UserInternalClient`로 조회·검증한 뒤 `orders`에 불변 스냅샷만 저장한다. (`addressUuid`·`shippingAddress` 미지정 시 `GET /internal/users/{accountUuid}/addresses/default` 조회, 없으면 `400 ORDER4000`)
  - ⚠️ 현재 `user-service`에는 주소록 API가 없다. (`/internal/profiles`만 존재) 경로·응답 계약을 user-service 담당자와 확정하기 전까지 `UserInternalClient`는 계약 초안으로만 둔다.
- **DDL (`OQ-2`):** `docs/order_db_ddl.sql`(order 모듈 전용)을 스키마 기준으로 관리한다. 결제 테이블은 `docs/payment_db_ddl.sql`(payment 모듈 전용)로 관리한다. 노션 설계서 8장 DDL은 구버전이다.
  - 운영·dev DB는 기동할 때 Flyway(`src/main/resources/db/migration`)로 맞춘다. 스키마를 바꾸면 `docs` DDL을 고치고 같은 변경을 새 버전 파일(V3~)로 추가한다. 이미 배포된 버전 파일은 고치지 않는다. `FlywayMigrationTest`가 마이그레이션 결과와 `docs` DDL이 같은지 확인한다.
- **결제 & 취소/환불 (`OQ-3`, `OQ-4`):**
  - PG는 **토스페이먼츠(TossPayments)** 를 사용한다.
  - `READY` 만료 TTL은 **15분**이며 만료 판단은 **`payment` 모듈이 소유**한다. (`order`는 만료 타이머를 두지 않음) 재고·쿠폰 서비스의 예약 만료는 이보다 길게 두는 최종 안전장치다.
  - `/payments/fail` PG 검증 통과 시 `payment` 모듈이 `payment.failed`를 발행하고, `order` 모듈이 이를 받아 `Order = CANCELED` 전환 및 `order.canceled`로 예약을 해제한다. (미결제 만료도 `payment.canceled(EXPIRED)`로 같은 경로)
  - `orderItem` 단위 **부분 취소·부분 환불**을 허용한다.
  - PG `UNKNOWN` 응답 시 정산/상태 보정 전 자동 실패 처리나 자원 해제를 **절대 금지**한다.
- **예약·보상 & Kafka (`OQ-5`, `OQ-6`):**
  - 재고·쿠폰은 **예약(`reserve`) → 결제 성공 시 확정(`confirm`) → 실패·취소·15분 만료 시 해제(`release`)** 3단계로 처리한다. (coupon-service, product-service에 3개 내부 API 필요)
  - **쿠폰은 `coupon-service` 단일 담당**이다. (플랫폼·판매자 쿠폰 모두 coupon-service에서 발행·예약·확정·해제, `CouponInternalClient` 하나만 호출) `shop-service`는 쇼핑몰 운영 상태 검증만 담당하며, 주문 흐름에서 shop-service 쿠폰 API를 호출하지 않는다.
  - 결제 승인·취소·장바구니(`CART`) 정리는 Outbox → Kafka 비동기 처리한다. `order.created`는 **결제 개시 신호**로만 쓰고 재고·쿠폰 예약에는 쓰지 않는다.
  - 아래 흐름을 기준으로 구현한다. (4-0 참고)
  - Kafka 메시지는 `common-event`(`com.teamon5:common-event`, order는 `v1.4.0` 사용)의 `EventEnvelope` 규격과 `EventJson` 직렬화를 사용한다. 이벤트 추가·발행·수신 방법은 `common-module/common-event/README.md`를 따른다.
  - 토픽은 도메인 단위(`order.events`, `payment.events`)이고 Kafka key는 `aggregateUuid`다. 구독자는 `eventType`으로 분기한다.
  - 판매자 매출 통계 API는 포함하지 않고 `order.paid` / `order.canceled` 원천 이벤트만 발행한다.
  - 회원 탈퇴(`auth.events` / `AccountWithdrawn`) 수신 시 `CREATED` 미결제 주문을 취소 요청하고(O-23), 결제된 주문은 그대로 진행한다. 4-1 보존 기간 결정 후 일반 운영 주문 데이터의 불필요한 수령인·프로필 정보는 즉시 마스킹·삭제하며 법정 보존 대상 거래기록만 분리 보관한다.

### 4-0. 주문·결제 이벤트 흐름 (확정)
> 이벤트 이름·토픽·payload 필드는 **`docs/order_event_contract.md`**(order)와 **`docs/payment_event_contract.md`**(payment)를 따른다. 아래 표의 `order.created` 같은 표기는 `order.events` 토픽의 `OrderCreated` 이벤트를 뜻한다. (이벤트별 토픽 사용 금지)

| 단계 | 트리거 | 처리 | 결과 |
|---|---|---|---|
| 1. 주문 생성 | 사용자 주문 요청 | `order`: 재고 `reserve`(동기 Feign) → 쿠폰 `reserve`(동기 Feign) | 둘 다 성공 시 주문 `CREATED` 저장 + `order.created` 발행 (같은 트랜잭션에 `order_outbox`) |
| 1-1. 쿠폰 예약 실패 | 쿠폰 `reserve` 실패 | 이미 성공한 재고를 **동기 `release`로 즉시 원복**, 주문은 저장하지 않음 | 클라이언트에 4xx 응답. **취소 이벤트는 발행하지 않음** (`payment`가 모르는 주문이므로) |
| 1-2. 동기 원복 실패 | 재고 `release` 실패 | `order_compensations`에 기록하고 재시도 (재고·쿠폰 서비스의 예약 만료가 최종 안전장치) | 로그·알림 |
| 2. 결제 개시 | `order.created` 수신 | `payment`: 결제 건 `READY` 생성 | — (결제 준비 조회 때 READY가 아직 없으면 `409 PAYMENT4090`, 프론트가 다시 조회. `docs/payment_api_spec.md`) |
| 3. 결제 성공 | PG 승인 | `payment`: `payment.approved` 발행 | `order`: `PAID` 전환 + `order.paid` 발행 → 재고·쿠폰 `confirm`, 장바구니 정리 |
| 4. 결제 실패 | PG 실패(`/payments/{paymentId}/fail`, 사용자 결제창 취소 `PAY_PROCESS_CANCELED`는 제외하고 READY 유지) 또는 승인 거절 | `payment`: `payment.failed` 발행 | `order`: `CANCELED` 전환 + `order.canceled` 발행 → 재고·쿠폰 `release` |
| 5. 미결제 만료 | READY 15분 경과 | **`payment`가 만료 판단** → `payment.canceled`(reason=`EXPIRED`) 발행. `PROCESSING`/`UNKNOWN`이면 만료시키지 않음 | `order`: `CANCELED` + `order.canceled` 발행 → 재고·쿠폰 `release` |
| 6. 주문 취소 요청 | 사용자 취소(결제 전·후 모두), 판매자 취소 승인 | `order`: `CANCEL_REQUESTED` 전환 + `order.cancel-requested` 발행 (부분 취소면 대상 `orderItem` 목록 포함). **이 시점에는 재고·쿠폰을 해제하지 않음** | `payment`가 수신 |
| 6-1. 결제 쪽 취소 처리 | `order.cancel-requested` 수신 | `payment`: 결제 전이면 `READY` 취소, 결제 후면 PG 환불(전체/부분) → 성공 시 `payment.canceled` 발행 | `order`: `CANCELED` / `PARTIALLY_CANCELED` + `order.canceled` 발행 → 재고·쿠폰 `release`(결제 전) 또는 복원(결제 후) |
| 6-2. 환불 실패 | PG 환불 실패 | `payment`: `payment.cancel-failed` 발행 | `order`: 원래 상태(`PAID` 등)로 복귀, 재고·쿠폰 **유지** |

- **원칙**: `order`는 스스로 만료시키거나 취소를 확정하지 않는다. 취소·만료의 확정은 항상 `payment` 이벤트(`payment.failed` / `payment.canceled`)를 받은 뒤에만 하며, `order.canceled`(재고·쿠폰 해제 신호)는 그때만 발행한다. 결제 진행 중 취소·만료가 겹쳐도 결제된 주문의 재고가 풀리지 않게 하기 위함이다.
- 모든 Consumer는 `EventEnvelope`의 이벤트 ID로 **멱등 처리**한다. (중복 수신 시 상태 전이를 다시 하지 않음)
- PG `UNKNOWN`은 위 흐름의 어느 이벤트도 발행하지 않고 보정 대상으로 남긴다. (자원 해제 금지 원칙 유지)
- **payment 모듈에서 결정할 사항 (order는 결과 이벤트만 신뢰, `docs/payment_development_plan.md`)**: 15분 만료 구현 방식, PG `UNKNOWN` 보정 주기. READY 생성 시점·토스 연동 방식·API 경로·이벤트 payload는 #103에서 확정(`docs/payment_api_spec.md`, `docs/payment_event_contract.md`).

### 4-1. 미결정 정책 (구현 전 확정 필요 · 추측 구현 금지)
- [ ] 부분 취소 시 쿠폰 할인액 배분 방식 (아이템 금액 비율 안분 등)과 배송비 환불 기준
- [ ] 탈퇴 회원 거래기록 보존 기간(전자상거래법 5년 기준)과 분리 보관 위치

---

## 5. Git, 브랜치, PR 및 보안 스캔 규칙
- **브랜치 전략:** `main`(배포) ← `develop`(통합) ← `feat/#이슈번호-기능명` (또는 `refactor/#...`, `fix/#...`)
  - `main`, `develop` 직접 푸시 및 리뷰어 승인 없는 머지를 금지한다.
- **이슈 백로그 & 발행:** 개발 계획과 이슈 초안은 **`docs/development_plan.md`** 에 둔다. GitHub 이슈는 미리 한꺼번에 만들지 않는다.
  - 개발자가 "O-xx 진행" 등으로 요청할 때 **해당 항목 하나만** 이슈로 발행하고, 발행한 이슈 번호와 상태를 문서 표에 기록한 뒤 작업을 시작한다.
  - 발행 직전 최신 `develop`·선행 작업(타 팀 요청 ID) 상태를 확인하고, 초안과 달라진 범위는 이슈 본문에 반영한다. 선행이 안 됐으면 `local` 대체 구현으로 갈지 먼저 묻는다.
  - 이슈 제목은 `{타입} : {한글 설명}`, 본문은 `### summary` / `### changes` / `### background` 형식을 쓴다. (live·coupon과 동일)
- **PR 크기:** PR 1건은 **변경 파일 20개 이하, 추가+삭제 500줄 이하**로 유지한다. 넘을 것 같으면 구현 전에 알리고 PR stack(`{타입}/#{이슈}-{이름}-{순번}`, 제목 끝 `[n/N]`)으로 나눈다.
- **커밋 컨벤션:** `{타입} : {한글 메시지} (#{이슈번호})` (예: `feat : 주문 생성 API 추가 (#12)`)
- **PR 템플릿:** `summary`, `changes`, `background (or etc.)`, `AI 활용 내역` + `Usage` 표, `Closes #이슈번호` 포함.
- **Notion 동기화:** 매 PR 초안 작성 시 Notion `주문서비스개발` 하위 문서를 최신화하고, 머지 후 코드리뷰 수정 사항은 `order-service 개발 규칙 & PR 코드리뷰 트러블슈팅`에 기록한다.
- **Snyk 보안 스캔:** 팀 규칙상 Snyk MCP 스캔은 `user-service`/`auth` 전용이므로, `order-service`에서는 사용자가 명시적으로 요청할 때만 실행한다.
- **승인 게이트:** 미정의 비즈니스 정책, DB 스키마 변경, 외부 PG 계약 변경, CI/CD 워크플로우 변경, 커밋·PR 머지는 사전 승인 후 진행한다.
