# order-service 개발 계획 · 이슈 백로그

> order 모듈(주문) 백로그. 결제(payment 모듈)는 [payment_development_plan.md](payment_development_plan.md)의 P-xx 백로그로 진행한다.

## 운영 규칙

- GitHub 이슈는 **미리 만들지 않는다.** 개발자가 `O-xx 진행`처럼 요청할 때 그 항목 **하나만** 이슈로 발행한다.
- 발행 전에 최신 `develop`과 선행 작업(타 팀 요청 ID, `docs/team_requests.md`) 상태를 확인하고, 달라진 범위는 이슈 본문에 반영한다.
- 발행하면 아래 표의 `이슈` 칸에 번호를, `상태` 칸을 `진행`으로 바꾼다. PR이 머지되면 `완료`로 바꾼다.
- 이슈 제목 `{타입} : {한글 설명}`, 본문 `### summary` / `### changes` / `### background` (live·coupon 형식).
- 상태: `대기`(바로 착수 가능) · `선행 필요`(타 팀 작업 필요, local 대체 구현 가능) · `보류`(정책 미결정) · `진행` · `완료`

## 확정 사항

| 항목 | 결정 |
|---|---|
| 라우팅 | live·coupon과 같은 경로 직접 라우팅: `/api/v1/orders/**`, `/api/v1/seller/shops/{shopId}/orders/**` (서비스 ID prefix·StripPrefix 없음) |
| 내부 API | `/internal/orders/**` (버전 없음) |
| api-docs | `/api/order/v3/api-docs` |
| 패키지 | order·payment 모듈 모두 모듈별 레이어드(`presentation/application/domain/infrastructure`) (#101) |

## 백로그

| 키 | 단계 | 제목 | 내부 선행 | 타 팀 선행 | 상태 | 이슈 |
|---|---|---|---|---|---|---|
| O-01 | 0. 기반 | docs : 패키지 구조를 live·coupon 모듈별 레이어드 구조로 정렬 | - | - | 완료 | #10 |
| O-02 | 0. 기반 | chore : 주문 모듈 패키지 뼈대와 로컬 개발 환경 구성 | O-01 | - | 완료 | #14 |
| O-03 | 0. 기반 | ci : 운영 배포용 docker compose 추가 및 배포 워크플로우 정리 | O-02 | - | 완료 | #16 |
| O-04 | 1. 도메인·영속 | feat : 주문 도메인 모델·VO 정의 | O-02 | - | 완료 | #18 |
| O-05 | 1. 도메인·영속 | feat : 주문 JPA 엔티티·매퍼·저장소 정의 | O-04 | - | 완료 | #27 |
| O-06 | 1. 도메인·영속 | feat : 주문 쿠폰·보상·Outbox 도메인 모델과 JPA 엔티티 정의 | O-04 | - | 완료 | #31 |
| O-07 | 1. 도메인·영속 | test : Testcontainers 통합·동시성 테스트 도입 | O-05 | - | 완료 | #37 |
| O-08 | 2. 조회 | feat : 내 주문 목록·상세 조회 API | O-05 | - | 완료 | #39 |
| O-09 | 2. 조회 | feat : 판매자 주문 목록·상세 조회 API | O-05 | - | 완료 | #43 |
| O-10 | 3. 주문 생성 | feat : 주문 생성용 상품·쇼핑몰·배송지 조회 연동 | O-02 | PR-3·4·5, SH-1·2, US-1 | 완료 | #48 |
| O-11 | 3. 주문 생성 | feat : 재고 예약·해제 연동 | O-02 | PR-1·2 | 완료 | #52 |
| O-12 | 3. 주문 생성 | feat : 쿠폰 할인 계산·예약·해제 연동 | O-06 | CP-1·2 | 완료 | #54 |
| O-13 | 3. 주문 생성 | feat : 주문 생성 API | O-10·11·12 | - | 완료 | #59 |
| O-14 | 3. 주문 생성 | feat : 동기 원복 실패 보상 재시도 스케줄러 | O-06·11·12 | - | 완료 | #67 |
| O-15 | 4. 이벤트 | feat : 주문 이벤트 Outbox 저장·Kafka 릴레이 (OrderCreated 발행) | O-06·13 | CM-1·3·4 | 완료 (CM-1 로컬 payload로 선행) | #70 |
| O-16 | 4. 이벤트 | feat : 결제 승인·실패 이벤트 처리 | O-15 | PA-6, CM-2 | 완료 (PA-6 로컬 payload로 선행) | #77 |
| O-17 | 5. 취소 | feat : 구매자 주문 취소 요청 API | O-15 | - | 완료 | #83 |
| O-18 | 5. 취소 | feat : 결제 취소·환불 결과 이벤트 처리 | O-17, P-10·11 | - | 완료 | #152 |
| O-19 | 5. 취소 | feat : 판매자 쓰기 API 쇼핑몰 관리자 권한 확인 | - | GW-2(권장) | 완료 | #88 |
| O-20 | 5. 취소 | feat : 판매자 주문 취소 API | O-17·19 | - | 완료 | #90 |
| O-21 | 5. 취소 | feat : 부분 취소 (정책 확정 후) | - | - | 보류 (4-1 부분 취소 정책) | - |
| O-22 | 6. 배송 | feat : 판매자 송장 등록·배송 상태 변경 API | O-15·19 | - | 완료 | #94 |
| O-23 | 7. 연동·운영 | feat : 회원 탈퇴 시 미결제 주문 취소 요청 | - | AU-1·2 | 완료 (마스킹은 4-1 보존 기간 결정 후 별도) | #199 |
| O-24 | 7. 연동·운영 | chore : Gateway 주문 API 라우팅 추가 | - | gateway 담당 | 완료 | gateway-server#3·#14 |
| O-25 | 7. 연동·운영 | feat : common-auth 적용과 X-Internal-Token·경로 권한 검증 | - | GW-2 | 완료 | #166 |
| O-26 | 7. 연동·운영 | feat : 재고·쿠폰 예약 Feign 클라이언트 연동 | O-11·12 | PR-2, CP-1·2, coupon-service#65 | 완료 | #168 |
| O-27 | 7. 연동·운영 | feat : 쿠폰 예약 해제 후 결제 완료 시 주문 시스템 취소 | O-17·26 | common-event 1.8.0 | 완료 | #172 |
| O-28 | 7. 연동·운영 | feat : 쇼핑몰·판매자 권한·배송지 실제 Feign 연동 | O-10·19 | SH-1·5, US-1 | 완료 | #188 |
| O-29 | 6. 배송 | feat : 구매자 주문 응답에 배송 정보 추가 | O-08·22 | - | 완료 | #190 |
| O-30 | 6. 배송 | feat : 구매 확정 API와 배송 완료 7일 후 자동 구매 확정 | O-22 | common-event 1.9.0 | 완료 | #192 |
| O-31 | 5. 취소 | feat : 반품 신청과 판매자 승인·거절 | O-22·30 | - | 완료 | #201 |
| O-32 | 7. 연동·운영 | feat : 재고 예약 확정 거절 시 주문 환불 요청 | O-27 | product-service#33 | 완료 | #176 |
| O-33 | 5. 취소 | feat : 구매자 주문 반품 목록과 판매자 반품 조회 API | O-31 | - | 완료 | #215 |

권장 착수 순서: 0단계(O-01~03) → 1단계(O-04~07) → 2단계 조회(O-08·09) → 3단계 생성(타 팀 API는 local 대체 구현으로 먼저) → 4~6단계.

## 이슈 초안

### O-01 · docs : 패키지 구조를 live·coupon 모듈별 레이어드 구조로 정렬

#### summary
order-service 개발 지침을 live-service·coupon-service와 같은 모듈별 레이어드 구조(`presentation/application/domain/infrastructure`)로 맞춘다.

#### changes
- `AGENTS.md` 2장: 모듈(`order`, `ordercoupon`, `ordercompensation`, `orderevent`)과 모듈 내부 구조, 레이어 규칙
- `CLAUDE.md` 추가 (live·coupon과 같은 목차: 빌드, 기술 스택, 패키지 구조, 핵심 규칙, 코드 규칙, 도메인 모델 규칙, 커밋 규칙, 작업 원칙)
- `docs/code-style.md`, `docs/convention.md`, `docs/common-module.md`, `docs/git-workflow.md` 추가 (live-service 기준, 주문 경로·에러 코드 `ORDER` 접두어로 수정)
- `LOOP.md` 3단계 DESIGN의 계층 이름을 새 구조로 수정

#### background
- 기존 `controller/service/repository/entity` 구조는 다른 서비스와 달라 리뷰·AI 지침이 엇갈린다.
- payment 모듈 구조는 payment 담당이 정한다. 이 이슈는 order 모듈만 다룬다.
- 라우팅은 live 방식 경로 직접 라우팅, 내부 API는 `/internal/orders/**`(버전 없음)로 확정. convention.md 경로 표에 반영한다.
- payment 모듈은 payment 담당이 헥사고날로 개발하므로 이 지침 대상에서 제외한다.
- 코드 변경 없음.

### O-02 · chore : 주문 모듈 패키지 뼈대와 로컬 개발 환경 구성

#### summary
주문 모듈 기본 패키지와 로컬 개발 환경(MySQL·Redis·Kafka)을 만든다.

#### changes
- `order`, `ordercoupon`, `ordercompensation`, `orderevent` 모듈 기본 패키지 (`.gitkeep`)
- `build.gradle`: `spring-cloud-starter-openfeign` 추가, `common-event` 의존성 추가
- `@EnableFeignClients`를 `OrderServiceApplication`에 선언
- `docker-compose-local.yml`(MySQL `order_db`, Redis, Kafka), `.env.example`, `spring.config.import`로 `.env` 읽기
- `springdoc.api-docs.path`를 `/api/order/v3/api-docs`로 변경 (Gateway Swagger 카탈로그 경로)
- `local` 프로필 `application-local.yaml`, `http/` 폴더
- `docs/order_db_ddl.sql`을 로컬 MySQL 초기화 스크립트로 연결

#### background
- live-service #1, coupon-service 초기 설정과 같은 방식이다.
- `.env`, `gradle.properties`는 커밋하지 않는다.
- 384MB 메모리 제한 때문에 쓰지 않는 스타터는 넣지 않는다.

### O-03 · ci : 운영 배포용 docker compose 추가 및 배포 워크플로우 정리

#### summary
운영 배포용 compose를 이 저장소에서 관리하고 `deploy-prod.yml`이 EC2에 복사해 배포하도록 맞춘다.

#### changes
- `docker-compose.prod.yml` 추가 (메모리 제한 384MB, `SPRING_PROFILES_ACTIVE=prod`, 호스트 포트 8083)
- `application-prod.yaml` 추가
- `deploy-prod.yml`: compose 복사, Secrets로 `.env` 작성

#### background
- live-service #29, #37과 같은 방식이다.
- 개발 서버 compose(`deploy-dev.yml`)는 인프라 저장소 관리 대상이라 수정하지 않는다.
- 접속 정보는 GitHub Secrets로만 넣는다.

### O-04 · feat : 주문 도메인 모델·VO 정의

#### summary
주문(`orders`), 쇼핑몰별 주문(`order_shops`), 주문 상품(`order_items`)의 도메인 모델과 규칙을 정의한다.

#### changes
- `order/domain/enums`: `OrderStatus`(CREATED, PAID, CANCEL_REQUESTED, CANCELED, PARTIALLY_CANCELED …), `OrderSource`(CART, DIRECT), `PurchaseChannel`(PRODUCT_PAGE, LIVE, SHORTFORM), `DeliveryStatus`, `StockReservationStatus`
- `order/domain/model`: `Order`, `OrderShop`, `OrderItem` (정적 팩토리 `create`, 복원 `restore`)
  - 상태 전이: `markPaid`, `requestCancel`(`status_before_cancel`, `cancel_request_uuid` 기록), `cancel`, `revertCancelRequest`
  - 금액 불변식: 최종 결제액 = 상품 금액 − 할인 + 배송비, 상품 줄 금액·할인 범위
  - 구매 경로 규칙: LIVE·SHORTFORM이면 `source_content_uuid` 필수
- `order/domain/exception`: `OrderErrorCode` (`ORDER` + 상태 3자리 + 순번)
- 단위 테스트: 상태 전이 허용·거부, 금액 불변식, 에러 코드(`ErrorCodeValidator`)

#### background
- 기준: `docs/order_db_ddl.sql`, `AGENTS.md` 4-0.
- 부분 취소(`PARTIALLY_CANCELED`) 금액 배분은 4-1 미결정이라 상태값만 두고 계산은 넣지 않는다.
- PR stack 예상: [1/2] Order·상태 전이 [2/2] OrderShop·OrderItem·금액 규칙

### O-05 · feat : 주문 JPA 엔티티·매퍼·저장소 정의

#### summary
주문 도메인 모델의 JPA 엔티티, 매퍼, 저장소 구현을 만든다.

#### changes
- `order/infrastructure/mysql`: `OrderEntity`, `OrderShopEntity`, `OrderItemEntity`, 매퍼, Spring Data 리포지토리
- `order/domain/repository`: `OrderRepository` / `order/infrastructure/repository`: `OrderRepositoryImpl`
- `orders`에 낙관적 락 `version` 추가 여부 결정 (상태 전이 경합 대비)
- 매퍼·저장소 단위 테스트

#### background
- JPA 연관관계를 쓰지 않고 `order_id`(내부 Long)로 참조한다. 외부에는 `order_uuid`만 노출한다.
- UUID는 `CHAR(36)`(`preferred_uuid_jdbc_type: CHAR`)로 저장한다.
- DDL 변경이 생기면 `docs/order_db_ddl.sql`을 함께 고치고 Flyway 마이그레이션(`db/migration` V3~)을 추가한다.

### O-06 · feat : 주문 쿠폰·보상·Outbox 도메인 모델과 JPA 엔티티 정의

#### summary
`order_coupons`, `order_compensations`, `order_outbox`, `order_processed_events`의 도메인 모델·엔티티·저장소를 만든다.

#### changes
- `ordercoupon`: `OrderCoupon`(쿠폰 스냅샷, `reservation_status`), `OrderCouponRepository`
- `ordercompensation`: `OrderCompensation`(대상, 재시도 횟수, 다음 시도 시각), 저장소
- `orderevent`: `OutboxEvent`, `ProcessedEvent`, 저장소 (`event_id` 유니크)
- 각 엔티티·매퍼·저장소 단위 테스트

#### background
- 모듈이 달라 O-05와 PR을 나눈다.
- 결제 테이블(`payment_*`)은 payment 담당 소유라 만들지 않는다.

### O-07 · test : Testcontainers 통합·동시성 테스트 도입

#### summary
Testcontainers로 MySQL·Redis·Kafka를 띄우는 통합·동시성 테스트 기반을 만든다.

#### changes
- Testcontainers(MySQL, Redis, Kafka) 의존성과 통합 테스트 기반 클래스
- 단위 테스트는 외부 인프라 없이 유지, 통합·동시성 테스트만 컨테이너 사용
- 첫 적용: 주문 상태 전이 경합(결제 승인과 취소 요청 동시), `(account_uuid, idempotency_key)` 중복 제출
- CI(`./gradlew clean build`)에서 Docker 실행 확인

#### background
- live-service #63과 같은 방식이다. 이후 생성·취소 이슈의 동시성 테스트가 이 기반을 쓴다.

### O-08 · feat : 내 주문 목록·상세 조회 API

#### summary
로그인한 구매자가 자기 주문 목록과 상세를 조회한다.

#### changes
- `GET /api/v1/orders`: 상태·기간 조건, 페이지(`page=0`, `size=20`)
- `GET /api/v1/orders/{orderId}`: 쇼핑몰별 묶음, 상품, 쿠폰, 배송 정보
- 소유권: `X-Account-Id`와 주문 `account_uuid`가 다르면 404 (존재 여부 노출 방지)
- Swagger Docs 인터페이스, `http/order.http`, Service·Controller 테스트

#### background
- 경로는 Gateway에서 그대로 전달된다(O-24). 컨트롤러에 서비스 prefix를 붙이지 않는다.
- 외부 서비스 호출 없이 주문 스냅샷만으로 응답한다.
- 헤더가 없으면 401(`COMMON4010`).

### O-09 · feat : 판매자 주문 목록·상세 조회 API

#### summary
판매자가 자기 쇼핑몰의 주문(`order_shops` 단위)을 조회한다.

#### changes
- `GET /api/v1/seller/shops/{shopId}/orders`: 상태·배송 상태·기간 조건, 페이지
- `GET /api/v1/seller/shops/{shopId}/orders/{orderShopId}`
- 수령인 정보는 배송 처리에 필요한 범위만 응답
- `SellerOrderController`, Docs, `http/seller-order.http`, 테스트

#### background
- convention에 따라 조회(GET)는 쇼핑몰 관리자 권한을 확인하지 않는다.
- 다른 쇼핑몰의 주문 상품은 응답에 넣지 않는다.

### O-10 · feat : 주문 생성용 상품·쇼핑몰·배송지 조회 연동

#### summary
주문 생성 시 서버 기준 가격·상태와 배송지를 가져오는 외부 클라이언트를 만든다.

#### changes
- `order/application/client`: `ProductClient`, `ShopClient`, `AddressClient`
- `order/infrastructure/client`: FeignClient와 어댑터 (product-service, shop-service, user-service `/internal/**`)
- 외부 에러 코드 전파, 그 외 오류는 502(`COMMON5020`)
- `local` 프로필용 고정 응답 구현(`@Profile("local")`)

#### background
- 선행(타 팀): PR-3, PR-4 상품 조회 API·`shop_uuid` / PR-5·SH-2 배송비 정책 / SH-1 쇼핑몰 조회 / US-1 배송지 조회 (`docs/team_requests.md`)
- 선행 API가 없으면 local 구현으로 먼저 개발하고 실제 연동은 API 확정 후 맞춘다.

### O-11 · feat : 재고 예약·해제 연동

#### summary
product-service 재고 예약(`reserve`)·해제(`release`)를 동기 호출하는 클라이언트를 만든다.

#### changes
- `order/application/client/StockClient`, Feign 어댑터
- `orderUuid` 기준 멱등 요청, 실패 응답을 주문 에러 코드로 변환
- `local` 프로필 고정 구현

#### background
- 선행(타 팀): PR-1 재고 예약 테이블, PR-2 reserve/confirm/release 내부 API.
- `confirm`은 `OrderPaid` 이벤트로 product가 처리하므로 order는 호출하지 않는다 (이벤트 계약 2-2).

### O-12 · feat : 쿠폰 할인 계산·예약·해제 연동

#### summary
coupon-service의 할인 계산과 쿠폰 예약·해제를 동기 호출한다.

#### changes
- `ordercoupon/application/client/CouponClient`, Feign 어댑터
- 할인액 계산 요청(회원, 쿠폰, 적용 대상 금액·상품·쇼핑몰)과 예약·해제 (`orderUuid` + `issuedCouponUuid` 멱등)
- `OrderCouponService`: 적용 쿠폰 스냅샷 저장
- `local` 프로필 고정 구현

#### background
- 쿠폰은 coupon-service 단일 담당, 예약 → 확정 → 해제(A안).
- 선행(타 팀): CP-1 reserve/confirm/release, CP-2 할인 계산 API. coupon-service의 `couponusage` 모듈에 들어갈 예정.

### O-13 · feat : 주문 생성 API

#### summary
구매자가 장바구니·바로구매로 주문을 생성한다. 재고·쿠폰 예약이 모두 성공해야 `CREATED`로 저장한다.

#### changes
- `POST /api/v1/orders` (`Idempotency-Key` 헤더 필수)
- `OrderCreateFacade` 흐름
  1. 상품·쇼핑몰·배송지 조회, 서버 기준 금액 계산 (클라이언트 가격 무시)
  2. 재고 `reserve` → 쿠폰 `reserve`
  3. 쿠폰 실패 시 재고 동기 `release` 후 4xx, 이벤트 없음 (AGENTS 4-0 1-1)
  4. 원복 실패 시 `order_compensations` 기록 (1-2)
  5. 주문·쇼핑몰별 주문·주문 상품·쿠폰 저장
- 중복 제출: `(account_uuid, idempotency_key)` 유니크, 같은 키 재요청은 기존 주문 반환
- 동시성 테스트: 같은 키 동시 2회 → 주문 1건
- `http/order.http`

#### background
- 외부 호출은 트랜잭션 밖, 저장은 마지막 한 트랜잭션.
- `OrderCreated` 발행은 O-15에서 붙인다 (common-event 반영 전이라도 생성 흐름은 먼저 완성).
- PR stack 예상: [1/4] 금액 계산 Service [2/4] 예약·원복 Service [3/4] Facade·저장 [4/4] Controller·DTO·Docs

### O-14 · feat : 동기 원복 실패 보상 재시도 스케줄러

#### summary
`order_compensations`에 남은 재고·쿠폰 해제 실패를 주기적으로 재시도한다.

#### changes
- `ordercompensation` 스케줄러: 다음 시도 시각이 지난 건 조회 → 해제 재호출 → 성공 시 완료, 실패 시 백오프
- 최대 재시도 초과 시 실패 상태로 두고 에러 로그
- 여러 인스턴스 중복 실행 방지 (조건부 UPDATE 선점)
- 동시성 테스트: 같은 건을 두 스케줄러가 동시에 집어도 한 번만 호출

#### background
- 재고·쿠폰 서비스의 예약 만료(PR-9, CP-8)가 최종 안전장치다.

### O-15 · feat : 주문 이벤트 Outbox 저장·Kafka 릴레이 (OrderCreated 발행)

#### summary
주문 상태 변경과 같은 트랜잭션에 `order_outbox`를 저장하고 릴레이가 `order.events`로 발행한다.

#### changes
- `orderevent`: `OrderEventPublisher`(Outbox 저장), 릴레이 스케줄러(미발행 조회 → Kafka 전송 → 발행 표시)
- `EventEnvelope`(aggregateType `ORDER`, key `orderUuid`)
- 주문 생성 흐름에 `OrderCreated` 저장 추가
- 테스트: 생성 롤백 시 Outbox 없음, 릴레이 재시도, Kafka 통합 테스트

#### background
- 선행(타 팀): CM-1 order payload, CM-3 `order.events` 토픽, CM-4 common-event 배포.
- payload는 `docs/order_event_contract.md` 2-1을 따른다.

### O-16 · feat : 결제 승인·실패 이벤트 처리

#### summary
`payment.events`의 `PaymentApproved`, `PaymentFailed`를 받아 주문 상태를 바꾸고 결과 이벤트를 발행한다.

#### changes
- `orderevent/infrastructure/messaging`: `payment.events` Consumer (group `order-service`)
- `PaymentApproved` → `PAID` + `OrderPaid`
- `PaymentFailed` → `CANCELED` + `OrderCanceled(wasPaid=false)`
- `order_processed_events`로 이벤트 ID 멱등, 상태 조건부 전이
- 동시성 테스트: 같은 이벤트 중복 수신, 승인과 취소 요청 경합

#### background
- 선행(타 팀): PA-6 이벤트 토픽·payload, CM-2.
- 재고·쿠폰 confirm/release는 product·coupon이 `OrderPaid`/`OrderCanceled`를 구독해 처리한다 (PR-6·7, CP-7).

### O-17 · feat : 구매자 주문 취소 요청 API

#### summary
구매자가 결제 전·후 주문 전체 취소를 요청한다. 주문은 `CANCEL_REQUESTED`로만 바꾸고 확정은 payment 결과를 기다린다.

#### changes
- `POST /api/v1/orders/{orderId}/cancel`
- 허용 상태 검사, `status_before_cancel`·`cancel_request_uuid` 기록
- `OrderCancelRequested`(requestedBy `BUYER`, reason) Outbox 저장
- 이미 요청된 주문 재요청 409, 배송 시작 이후 409
- 동시성 테스트: 취소 요청 연타, 결제 승인과 경합

#### background
- 이 시점에는 재고·쿠폰을 해제하지 않는다 (AGENTS 4-0 6행).
- 부분 취소는 4-1 미결정이라 O-21에서 다룬다.

### O-18 · feat : 결제 취소·환불 결과 이벤트 처리

#### summary
`PaymentCanceled`(취소·환불·만료)와 `PaymentCancelFailed`를 받아 취소를 확정하거나 원상태로 되돌린다.

#### changes
- `PaymentCanceled` → `CANCELED` + `OrderCanceled`(`wasPaid`, `canceledItems`, `restoredCoupons`, `refundedAmount`)
  - reason `EXPIRED`(미결제 15분 만료)도 같은 흐름
- `PaymentCancelFailed` → `status_before_cancel`로 복귀, 재고·쿠폰 유지
- `cancelRequestUuid`로 요청과 결과 대조, 다르면 무시하고 로그
- 멱등·경합 테스트

#### background
- 선행(타 팀): PA-2 만료, PA-3 취소 처리, PA-4 `PaymentCancelFailed` 신설.
- order는 스스로 취소·만료를 확정하지 않는다.

### O-19 · feat : 판매자 쓰기 API 쇼핑몰 관리자 권한 확인

#### summary
판매자 생성·수정 API 앞단에서 shop-service로 쇼핑몰 관리자 권한을 확인한다.

#### changes
- `order/application/client/ShopAuthorizationClient`, Feign 어댑터
- shop-service 403·404 → 403(`COMMON4030`), 그 외 → 502(`COMMON5020`)
- `local` 프로필은 항상 `OWNER`

#### background
- live-service #59와 같은 방식이다. O-20, O-22보다 먼저 한다.
- 관련: GW-2 `X-User-Role` 헤더.

### O-20 · feat : 판매자 주문 취소 API

#### summary
판매자가 자기 쇼핑몰 주문을 취소 요청한다.

#### changes
- `POST /api/v1/seller/shops/{shopId}/orders/{orderShopId}/cancel`
- 권한 확인(O-19) 후 `CANCEL_REQUESTED` + `OrderCancelRequested`(requestedBy `SELLER`)
- 여러 쇼핑몰이 섞인 주문은 4-1 결정 전까지 409로 막는다
- 테스트, `http/seller-order.http`

#### background
- 여러 쇼핑몰 주문의 한 쇼핑몰만 취소하면 부분 취소가 되므로 O-21 결정에 따른다.

### O-21 · feat : 부분 취소 (정책 확정 후)

#### summary
주문 상품 일부 취소와 환불 금액 계산을 구현한다.

#### changes
- 대상 상품 지정 취소 요청, `PARTIALLY_CANCELED` 전이
- 쿠폰 할인 배분, 배송비 환불 계산

#### background
- **보류**: `AGENTS.md` 4-1(쿠폰 할인 배분, 배송비 환불 기준) 확정 전에는 착수하지 않는다.

### O-22 · feat : 판매자 송장 등록·배송 상태 변경 API

#### summary
판매자가 쇼핑몰별 주문에 송장을 등록하고 배송 상태를 바꾼다.

#### changes
- `PATCH /api/v1/seller/shops/{shopId}/orders/{orderShopId}/delivery` (택배사, 송장번호, 상태)
- 배송 상태 전이 규칙, `PAID`가 아니면 409
- `OrderDeliveryUpdated` Outbox 저장 (알림용)
- 상태 전이 경합 테스트, `http/seller-order.http`

#### background
- 권한 확인은 O-19를 쓴다.

### O-23 · feat : 회원 탈퇴 시 미결제 주문 취소 요청

#### summary
회원 탈퇴 이벤트(`auth.events` / `AccountWithdrawn`)를 받아 탈퇴 회원의 결제 전(`CREATED`) 주문을 시스템 사유로 취소 요청한다.

#### changes
- `auth.events` Consumer, eventId 멱등 처리
- `CREATED` 주문마다 `OrderCancelRequested(FULL, requestedBy=SYSTEM, reason=USER_WITHDRAWN)`
- payment PG 취소 사유 문구에 `USER_WITHDRAWN` 추가

#### background
- AU-1·AU-2 완료(auth #30·#33, common-event 1.10.0).
- 결제된 주문은 그대로 둔다(배송·자동 구매 확정 진행).
- 개인정보 마스킹(`personal_info_masked_at`)은 4-1 보존 기간 결정 후 별도 이슈로 진행한다.

### O-24 · chore : Gateway 주문 API 라우팅 추가

#### summary
gateway-server에 주문 API 라우팅을 추가한다. (gateway-server 저장소 작업, 요청서 GW-1)

#### changes
- live·coupon과 같은 경로 직접 라우팅 (prefix 제거 없음) → `lb://order-service`
  - 구매자 `/api/v1/orders/**`
  - 판매자 `/api/v1/seller/shops/*/orders/**`
  - 결제 `/api/v1/payments/**` (결제 백로그 P-16)
  - api-docs `/api/order/v3/api-docs`
- `/order-service/**` prefix 라우트와 `/internal/**` 라우트는 만들지 않는다.

#### background
- live-service #36과 같은 방식이다.
- 진행 상황: 구매자(`/api/v1/orders/**`) 라우트와 Swagger 카탈로그(`/api/order/v3/api-docs`)는 gateway-server develop에 있다. 판매자 라우트는 gateway-server#3으로 추가한다. 결제 라우트는 결제 API 경로 확정 후 추가한다(P-16).
- 판매자 경로와 다른 서비스 판매자 경로(`/api/v1/seller/shops/*/lives/**` 등)가 겹치지 않는지 확인한다.

### O-28 · feat : 쇼핑몰·판매자 권한·배송지 실제 Feign 연동

#### summary
쿠폰 연동 테스트(#177·#181) 때문에 모든 프로필에서 켜 둔 쇼핑몰·판매자 권한·배송지 고정 구현을 `local` 전용으로 되돌리고, 나머지 프로필은 shop-service·user-service 내부 API를 부른다.

#### changes
- `ShopClientAdapter`, `ShopAuthorizationClientAdapter`를 `!local` 빈으로 등록, `LocalShopClient`·`LocalShopAuthorizationClient`는 `local` 전용
- user-service 배송지 내부 API(`/internal/users/{accountUuid}/addresses/{addressUuid}`, `/default`) Feign 클라이언트와 `AddressClientAdapter` 추가. 404는 배송지 없음, 그 밖의 실패는 502. `LocalAddressClient`는 `local` 전용, `UnavailableAddressClient` 삭제

#### background
- 판매자 권한 확인이 항상 `OWNER`라 누구나 다른 쇼핑몰 주문을 조회·취소·발송 처리할 수 있던 문제를 막는다.
- 제외: 상품 조회·재고 예약. product 내부 API에 옵션별 정가·판매가가 없어(PR-10) 상품은 고정 구현을 유지하고, 고정 상품 ID로는 실제 재고 예약이 실패하므로 재고 호출도 상품 연동 때 함께 켠다. 쇼핑몰 소속 확인 생략(#181)도 그때 되돌린다.
- 쇼핑몰 응답에 로고·배송비 정책이 없어 배송비는 0원으로 계산된다(SH-1·SH-2).

### O-29 · feat : 구매자 주문 응답에 배송 정보 추가

#### summary
구매자 주문 목록·상세의 쇼핑몰 묶음(`OrderShopResponse`)에 택배사·송장번호·발송 시각·배송 완료 시각을 추가한다.

#### changes
- `OrderShopResponse`에 `courierCompany`, `trackingNumber`, `shippedAt`, `deliveredAt` 추가 (발송 전이면 null)

#### background
- 판매자 응답에는 있는데 구매자 응답에는 없어 프론트 배송 조회 화면이 택배사·송장번호를 보여주지 못한다.
- O-22에서 저장하는 `Shipment`를 그대로 쓴다. DB·이벤트 변경 없음. 택배사 연동 배송 이력은 제외.

### O-30 · feat : 구매 확정 API와 배송 완료 7일 후 자동 구매 확정

#### summary
구매자가 배송이 끝난 주문의 구매를 확정하고(`POST /api/v1/orders/{orderId}/confirm`), 확정하지 않은 주문은 마지막 배송 완료 7일 뒤 시스템이 확정한다. 확정되면 `OrderCompleted`를 발행한다.

#### changes
- [1/3] `Order.complete()`: `PAID`이고 모든 쇼핑몰 묶음이 `DELIVERED`일 때만 `COMPLETED`, 아니면 409(`ORDER4090`, `ORDER40910`). DDL에만 있던 `orders.completed_at`을 엔티티·도메인에 연결, 주문 상세 응답에 `completedAt` 추가
- [2/3] 구매자 구매 확정 API. 이미 확정된 주문은 같은 결과를 200으로 돌려주고 이벤트를 다시 남기지 않는다. 같은 트랜잭션에 Outbox `OrderCompleted`(`completedBy=BUYER`) 저장
- [3/3] 배송 완료 7일이 지난 `PAID` 주문을 배치로 확정하는 스케줄러(`completedBy=SYSTEM`)

#### background
- 확정 단위는 주문 전체다. 쇼핑몰별 확정은 부분 확정·정산 정책이 정해진 뒤 다룬다.
- `OrderCompletedEvent`는 common-module#42로 common-event 1.9.0에 추가했다. 처음에는 같은 필드·eventType의 로컬 payload로 발행했고, #197에서 공통 클래스로 바꿨다.
- 구독 예정: user-service 마이페이지 집계, notification, 정산. 모르는 eventType은 각 컨슈머가 무시하므로 먼저 발행해도 영향이 없다.

### O-31 · feat : 반품 신청과 판매자 승인·거절

#### summary
구매자가 배송 완료된 주문의 반품을 신청하고, 판매자가 승인하면 기존 취소 경로(`OrderCancelRequested`, reason `SELLER_APPROVED_RETURN`)로 전액 환불을 요청한다. 거절하면 배송 완료로 돌아간다.

#### changes
- [1/8] 주문 반품 상태 전이(신청·거절·승인·환불 완료·환불 실패), 취소 사유 `SELLER_APPROVED_RETURN`, 반품 에러 코드
- [2/8] 반품 도메인(`OrderReturn`, 사유·회수 방법·상태, 구매자 귀책 반품 배송비)
- [3/8] `order_returns` 테이블과 저장소
- [4/8] 구매자 반품 신청·조회 서비스, 반품 신청 중 자동 구매 확정 제외
- [5/8] 구매자 반품 신청·조회 API
- [6/8] 판매자 반품 승인·거절 서비스, payment 취소 사유 문구
- [7/8] 판매자 반품 승인·거절 API
- [8/8] 환불 결과 이벤트로 반품 완료·복귀, 이벤트 계약 문서

#### background
- 단일 쇼핑몰 주문의 전체 반품만 받는다. 여러 쇼핑몰 주문·상품 단위 반품은 부분 환불이라 4-1 결정과 payment 부분 환불 지원 후 확장한다.
- 환불은 전액이다. 구매자 귀책(단순 변심, 사이즈·색상) 반품 배송비 6,000원은 기록만 하고 환불액에서 빼지 않는다.
- 반품은 배송 완료 후 구매 확정 전에만 신청할 수 있고, 신청 중에는 자동 구매 확정에서 빠진다. 거절되면 배송 완료로 돌아가 다시 확정 대상이 된다.
- 첨부 사진·회수지는 저장소·주소 연동이 정해지면 추가한다. 회수지는 주문 배송지를 쓴다.
- 환불이 끝나면 주문 `CANCELED`, 쇼핑몰 묶음 배송 `RETURNED`, 상품 `REFUNDED`. 환불이 실패하면 반품 요청으로 돌아가 다시 승인할 수 있다.
