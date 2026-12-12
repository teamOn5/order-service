# order-service → 팀원 요청서

> 작성: 2026-12-03 · order-service 담당
> 근거 문서: `AGENTS.md` 4-0(주문·결제 흐름), `docs/order_event_contract.md`(이벤트 계약), `docs/order_db_ddl.sql`(주문 DDL)
> 우선순위 — **P0**: 없으면 주문 생성 자체가 불가 · **P1**: 결제·취소·정산 흐름에 필요 · **P2**: 정합성·운영 개선
> 각 섹션은 해당 담당자에게 그대로 전달할 수 있게 작성했다. 회신이 필요한 항목은 **[회신]** 으로 표시.

---

## 0. 팀 공통 규칙 제안 (전원)

| # | 규칙 | 이유 | 현재 어긋난 곳 |
|---|---|---|---|
| T1 | 서비스 간 참조는 **UUID `CHAR(36)`만** 사용. 내부 BIGINT id를 다른 서비스에 노출·저장하지 않는다 | 다른 서비스 DB의 내부 id는 의미가 없고 이관 시 깨진다 | `user_coupons.order_id BIGINT`, `coupon_product_targets.product_id BIGINT`, `shortforms.seller_id BIGINT`, `live_products.live_id`(내부) |
| T2 | UUID 저장 타입은 **`CHAR(36)`** 으로 통일 | 비교·조인 시 변환 버그 방지 | `coupon.coupon_uuid BINARY(16)`, `유저.uuid VARCHAR(100)` |
| T3 | 회원 참조는 **`account_uuid`** (auth-service 발급, JWT `sub` = Gateway `X-Account-Id`) | 모든 서비스가 같은 값으로 회원을 식별 | 여러 테이블의 `user_id BIGINT` |
| T4 | 금액은 **`BIGINT`(원 단위)** | 주문·결제가 BIGINT. 소수점 금액 없음 | 쿠폰 테이블의 `DECIMAL(12,2)` |
| T5 | 서비스 간 내부 API는 **`/internal/**`** (`/api/v1` 없이), 응답은 `ApiResponse` | 외부 라우트(`/api/v1/**`)와 분리 | 노션 설계서의 `/api/v1/internal/**` |
| T6 | Outbox·이벤트 필드는 **common-event 기준** (`event_id`, `aggregate_type`, `aggregate_uuid`, `occurred_at`) | 구독 측 파싱 통일 | `product_outbox.event_uuid`, `aggregate_id BIGINT/VARCHAR` |
| T7 | 토픽은 **도메인 단위** (`order.events`, `payment.events` …), Kafka key = `aggregateUuid` | 같은 엔티티의 이벤트 순서 보장 | 노션의 이벤트별 토픽 (`order.created` 등) |

**[회신]** T1~T7 동의 여부 (특히 T1·T3은 기존 코드 변경이 생기는 팀이 있음)

---

## 1. common-module 담당 — P0

| # | 요청 | 비고 |
|---|---|---|
| CM-1 | `common-event`에 `order` 도메인 패키지 추가: `OrderEvent`, `OrderEventType`, payload record 5종(`OrderCreated` / `OrderPaid` / `OrderCancelRequested` / `OrderCanceled` / `OrderDeliveryUpdated`) + 공통 record(`OrderItemLine`, `AppliedCoupon`) | 필드는 `order_event_contract.md` 2장. PR은 order 담당이 올리고 리뷰 요청해도 됨 |
| CM-2 | `payment` 도메인 패키지 자리 마련 (payload는 결제 백로그 P-15에서 작성) | |
| CM-3 | `EventTopics`에 `ORDER_EVENTS = "order.events"`, `PAYMENT_EVENTS = "payment.events"` 추가 | |
| CM-4 | 위 반영 후 `common-event` 새 버전 배포 | 각 서비스가 의존성 올려야 사용 가능 |

**[회신]** order 담당이 CM-1·CM-3 PR을 직접 올려도 되는지, 배포 일정

> 진행: CM-1·CM-4와 CM-3의 `ORDER_EVENTS`는 common-module#21로 반영, common-event 1.4.0 배포 (order-service #99에서 전환). `PAYMENT_EVENTS`와 payment 패키지(CM-2)는 결제 구현 때 추가.

---

## 2. product-service 담당

| # | 우선 | 요청 | 이유 |
|---|---|---|---|
| PR-1 | **P0** | **재고 예약 테이블** 추가 (`order_uuid`, 옵션조합, 수량, 상태 `RESERVED/CONFIRMED/RELEASED/RESTORED`, `expires_at`) | 현재 `product_inventory`는 `stock_quantity`뿐이라 주문별로 얼마를 잡았는지 알 수 없음 |
| PR-2 | **P0** | 내부 API `POST /internal/stocks/reserve`, `.../confirm`, `.../release` — **`orderUuid` 기준 멱등** (같은 요청 재시도 시 중복 차감 없음) | 주문 생성 시 동기 호출, 실패 시 보상 호출 |
| PR-3 | **P0** | `product`에 **`shop_uuid`** 추가, 상품 조회 내부 API 응답에 포함 | 주문을 쇼핑몰별로 묶고 판매자 권한 검사 (현재 `product_option_read`에만 있음) |
| PR-4 | **P0** | 상품 조회 내부 API (주문용): 판매가·정상가·판매 상태·옵션명·**대표 이미지 URL**·`shop_uuid` | 주문은 클라이언트 가격을 믿지 않고 서버에서 재계산 후 스냅샷 저장 |
| PR-5 | **P0** | **배송비 정책** (쇼핑몰별 기본 배송비, 무료배송 기준액 등) — product와 shop 중 누가 가질지 shop 담당과 결정 | ERD 전체에 배송비 원천이 없음. 주문이 배송비를 계산할 수 없음 |
| PR-6 | P1 | `OrderPaid` 구독 → 재고 `confirm` + `cartItemUuid` 있는 장바구니 항목 삭제 | 이벤트 계약 2-2 |
| PR-7 | P1 | `OrderCanceled` 구독 → `wasPaid=false`면 예약 해제, `true`면 재고 복원 | 이벤트 계약 2-4. **`OrderCancelRequested`에는 반응하지 않음** |
| PR-8 | P1 | 장바구니 테이블 정리(`Untitled`, `Untitled2` → 정식 이름), 장바구니 항목에 **`purchase_channel`**, **`source_content_uuid`** 저장 | 장바구니 주문도 상품별 구매 경로(라이브/숏폼/상품페이지)를 주문에 넘기기 위함 |
| PR-9 | P1 | 예약 `expires_at`은 결제 만료(15분)보다 **길게** (예: 30분) | 결제 만료 → 주문 취소 → 해제가 정상 경로. 예약 만료는 최종 안전장치 |
| PR-10 | **P0** | 주문용 상품 조회 내부 API: `(productUuid, optionCombinationUuid)` 여러 건을 한 번에 받아 옵션별 **정가·판매가**(옵션 추가금 반영), 주문 가능 여부, 옵션명, 대표 이미지, `shop_uuid` 반환 | 현재 `/internal/v1/products`는 최저가·최고가만 있어 주문 금액을 계산할 수 없다. 이 API가 생기면 order의 상품 조회·재고 예약을 실제 호출로 바꾼다(O-28 제외 범위) |

**[order 구현 형식]** order의 Feign 클라이언트는 아래 형식으로 호출한다 (PR-2).

| API | 요청 | 응답 |
|---|---|---|
| `POST /internal/stocks/reserve` | `{ "orderUuid", "items": [ { "productUuid", "optionCombinationUuid", "quantity" } ] }` (옵션 없는 상품은 `optionCombinationUuid`가 null) | 본문 없음. 성공 200, 하나라도 재고가 부족하면 전체 실패 409 |
| `POST /internal/stocks/release` | `{ "orderUuid" }` | 본문 없음. 성공 200. 이미 해제했거나 예약이 없어도 200 |

**[회신]**
- 옵션 없는 상품에도 **기본 옵션조합이 항상 생기는지** (생기면 주문의 `option_combination_uuid`를 NOT NULL로 변경)
- 배송비 정책 소유 (PR-5)
- 재고 예약·해제 API 경로·요청/응답 형식 초안

---

## 3. coupon-service 담당

> 결정 사항: **주문에 쓰는 쿠폰은 coupon-service 단일 담당** (플랫폼·판매자 쿠폰 모두). 주문 흐름에서 shop-service 쿠폰 API는 호출하지 않는다.

### 3-0. 쿠폰 처리 방식 — **예약 3단계(A안) 확정**

| 시점 | coupon-service 처리 | `user_coupons.status` |
|---|---|---|
| 주문 생성 (동기 Feign) | `reserve` (`order_uuid` 기록) | `issued` → `reserved` |
| 결제 성공 (`OrderPaid` 구독) | `confirm` | `reserved` → `used` |
| 결제 실패·만료·결제 전 취소 (`OrderCanceled`, `wasPaid=false`) | `release` | `reserved` → `issued` |
| 결제 후 취소·환불 (`OrderCanceled`, `wasPaid=true`) | 복원 (정책에 따름) | `used` → `issued` |
| 주문 생성 중 다른 단계 실패 (보상, 동기) | `release` | `reserved` → `issued` |

- 결제 전/후 상태가 구분되어 통계·CS 대응이 쉽다. (`user_coupons.status`에 `reserved`가 이미 있음)
- `reserved` 상태 쿠폰은 다른 주문에 사용할 수 없다.
- 예약 만료(안전장치)는 결제 만료 15분보다 길게 둔다. (정상 경로는 결제 만료 → 주문 취소 → `release`)

### 3-1. 요청

| # | 우선 | 요청 | 이유 |
|---|---|---|---|
| CP-1 | **P0** | 내부 API `reserve` / `confirm` / `release` (+ 결제 후 취소용 복원) — **`orderUuid` + `issuedCouponUuid` 기준 멱등** | 주문 생성 시 `reserve`·보상 `release`는 동기 호출, `confirm`·해제·복원은 이벤트 구독 |
| CP-2 | **P0** | 쿠폰 검증·할인액 계산 내부 API: 입력(회원, 쿠폰, 적용 대상 금액·상품·쇼핑몰) → 할인액, 사용 가능 여부 | 주문이 할인액을 서버 기준으로 확정 |
| CP-3 | **P0** | `coupon` / `coupons` **두 테이블 중복 정리** | 어느 쪽이 원본인지 불명확 |
| CP-4 | P1 | `user_coupons.order_id BIGINT` → **`order_uuid CHAR(36)`** | T1. 주문은 UUID만 넘김 |
| CP-5 | P1 | `coupon_product_targets.product_id` → `product_uuid`, `coupon_issuers.seller_id` → **`shop_uuid`** | T1. 판매자 쿠폰을 쇼핑몰 기준으로 |
| CP-6 | P1 | 금액 `DECIMAL` → `BIGINT`, `coupon_uuid BINARY(16)` → `CHAR(36)` | T2·T4 |
| CP-7 | P1 | `OrderPaid`(confirm) / `OrderCanceled`(`wasPaid`로 해제·복원 구분) 구독 | 이벤트 계약 2-2, 2-4 |
| CP-8 | P1 | 예약 만료 시각 (결제 만료 15분보다 길게, 예: 30분) | 최종 안전장치 |

**[order 구현 형식]** order의 Feign 클라이언트는 아래 형식으로 호출한다. 예약은 coupon-service#68 `InternalUserCouponReservationController` 형식이고, 해제는 요청이다. 응답 본문은 `ApiResponse`로 감싸지 않는다. quote(CP-2)가 없어 지금은 호출하지 않고 예약 응답의 `discountAmount`로 주문 금액을 계산한다. 쿠폰 이름·정책은 임시 값(이름 "쿠폰", 할인액만큼의 정액)으로 저장한다.

| API | 요청 | 응답 |
|---|---|---|
| `POST /internal/v1/user-coupons/{userCouponId}/reservations` | `{ "orderId", "userId", "shopId", "orderAmount" }` | 200, 본문 `userCouponId`, `status`, `discountAmount`, `reservedAt`. 에러 코드는 coupon-service#65 그대로 |
| (미사용) `POST /internal/v1/user-coupons/{userCouponId}/quote` (CP-2) | `{ "userId", "shopId", "orderAmount" }` | 본문: `couponId`, `couponName`, `couponDescription`, `discountType`(`FIXED`·`PERCENT`), `fixedDiscountAmount`, `discountRate`, `maxDiscountAmount`, `minimumOrderAmount`, `discountAmount`. 쓸 수 없으면 예약과 같은 에러 코드 |
| `POST /internal/v1/user-coupons/reservations/release` (CP-1) | `{ "orderId" }` | 주문의 예약을 모두 해제하고 200. 예약이 없어도 200 |

**[회신]** 내부 API 경로·요청/응답 초안, 부분 취소 시 쿠폰 복원 정책(쇼핑몰 최소주문금액 미달 시 등)

---

## 4. shop-service 담당

| # | 우선 | 요청 | 이유 |
|---|---|---|---|
| SH-1 | **P0** | 쇼핑몰 조회 내부 API (`/internal/shops/{shopUuid}`): 운영 상태, 이름, **로고 URL** | 주문 시 운영 상태 검증 + 스냅샷 |
| SH-2 | **P0** | (PR-5) 배송비 정책을 shop이 가진다면 쇼핑몰별 배송비 정책 추가 | product 담당과 결정 |
| SH-3 | P1 | **`shop_coupon`, `shop_coupon_issue` 처리 팀 합의** — 판매자 쿠폰이 coupon-service로 일원화되므로 주문에서 쓰지 않음 | ⚠️ 기존 `SellerShopCouponController` 등 코드 영향 |
| SH-4 | P2 | 내부 API 경로 `/api/v1/internal/**` → `/internal/**` | T5 |
| SH-5 | **P1** | 쇼핑몰 관리자 권한 조회 내부 API: `GET /api/v1/internal/shops/{shopUuid}/admins/{accountUuid}/permissions` → `{ "shopRole": "OWNER" }`, 관리자가 아니면 403 또는 404 | 판매자 주문 조회·취소·배송 처리 권한 확인 (order #88). live-service #59와 같은 계약 |

**[회신]** SH-3 진행 방향 (coupon-service로 이관 / 폐기 / 주문 외 용도로 유지)

---

## 5. user-service 담당

| # | 우선 | 요청 | 이유 |
|---|---|---|---|
| US-1 | **P0** | 배송지 내부 API: `GET /internal/users/{accountUuid}/addresses/{addressUuid}` (본인 소유 검증 포함), `GET /internal/users/{accountUuid}/addresses/default` | 현재 주소록 API 없음 (`/internal/profiles`만 존재). 주문 시 배송지 스냅샷 원천 |
| US-2 | P1 | `user_delivery_addresses.user_id BIGINT` 등 회원 참조 → `account_uuid` | T1·T3 |
| US-3 | P2 | 주문자 **실명** 제공 가능 여부 (현재 프로필에 닉네임·전화·이메일만 있음) | 없으면 주문은 수령인 정보만 사용 (`orderer_name` NULL 유지) |

**[회신]** US-1 응답 필드(수령인, 연락처, 우편번호, 주소, 상세주소, 별칭, 요청사항), US-3

---

## 6. auth-service 담당

| # | 우선 | 요청 | 이유 |
|---|---|---|---|
| AU-1 | P1 | Outbox **Kafka relay 구현** | 현재 `LoggingAuthEventRelay`라 이벤트가 로그로만 나감. **완료**: auth #30 (`ACCOUNT_WITHDRAWN`만 Kafka 발행) |
| AU-2 | P1 | **회원 탈퇴 이벤트** 발행 (최소 `accountUuid`, `withdrawnAt`, aggregateType `USER`) | 탈퇴 회원의 미결제 주문 취소, 개인정보 마스킹. **완료**: common-event 1.10.0 `AccountWithdrawnEvent`, auth #33 |

**[회신]** 탈퇴 이벤트 이름·토픽: `auth.events` / `AccountWithdrawn` (key `accountUuid`)

---

## 7. payment 모듈 (order-service 내)

> 2026-12-07부터 order 담당이 결제도 맡아 아래 항목은 팀 요청이 아니라 [결제 백로그](payment_development_plan.md)로 직접 진행한다(#101). 표는 order가 동작하기 위해 필요한 **최소 계약**으로 남긴다.

| # | 요청 | 근거 |
|---|---|---|
| PA-1 | `OrderCreated` 수신으로 결제 개시. **READY 생성 시점과 `/payments/ready`에서 이벤트 미도착 시 처리는 payment가 결정** | 계약 2-1 |
| PA-2 | READY **15분 만료는 payment가 판단** → `PaymentCanceled(reason=EXPIRED)`. `PROCESSING`/`UNKNOWN`은 만료시키지 않음 | AGENTS 4-0 5행 |
| PA-3 | `OrderCancelRequested` 처리: 결제 전 READY 취소 / 결제 후 PG 환불(부분 포함). 결과 이벤트에 **`cancelRequestUuid` 그대로 반환** | 계약 2-3, 3-1 |
| PA-4 | 환불 실패 이벤트 **`PaymentCancelFailed` 신설** | 실패 시 order가 원상태 복귀 |
| PA-5 | **결제 승인과 취소 요청이 겹칠 때**: 승인 직후 대기 중인 취소 요청을 환불로 이어서 처리 | 계약 4장 마지막 시나리오 |
| PA-6 | 이벤트는 `payment.events` 토픽, aggregateType `PAYMENT`, key `paymentUuid`, payload에 `orderUuid` 필수 | 계약 0장 |

확정 명세(#103): `docs/payment_db_ddl.sql`, `docs/payment_api_spec.md`, `docs/payment_event_contract.md`

대응: PA-1 → P-04, PA-2 → P-10, PA-3·4 → P-11, PA-5 → P-12, PA-6 → P-03

---

## 8. gateway 담당

| # | 우선 | 요청 | 이유 |
|---|---|---|---|
| GW-1 | **P0** | 주문 라우트 추가 (live·coupon과 같은 경로 직접 라우팅): `/api/v1/orders/**`, `/api/v1/seller/shops/*/orders/**`, `/api/v1/payments/**`, api-docs `/api/order/v3/api-docs` → `lb://order-service`. `/order-service/**` prefix 라우트와 `/internal/**` 라우트는 만들지 않음 | 내부 API(`/internal/orders/**`)를 외부에 노출하지 않기 위함. 완료: 구매자 라우트·Swagger 카탈로그, 판매자 라우트 gateway-server#3, 결제 라우트 gateway-server#14 |
| GW-2 | P1 | **`X-User-Role`** 헤더 주입 (MEMBER / SELLER / MANAGER) | 판매자 주문·배송 API 권한 검증. **완료**: Gateway가 역할 헤더와 서명을 넣고 `/api/v1/seller/**`는 SELLER·MANAGER만 통과시킨다 |
| GW-3 | P2 | user-service 이름 변경(`user-profile-service`)에 맞춘 라우트 PR #2 머지 여부 | gateway-server PR #2 |

---

## 9. notification / live / shortform 담당 — P2

| 대상 | 요청 |
|---|---|
| notification | `order.events` 구독: `OrderCreated`(접수), `OrderPaid`(결제 완료), `OrderCanceled`(취소·환불), `OrderDeliveryUpdated`(배송 시작·완료) |
| live / shortform | 판매 집계가 필요하면 `OrderPaid` / `OrderCanceled`의 `items[].purchaseChannel`, `sourceContentUuid` 사용 (라이브 = `live_uuid`, 숏폼 = `public_id`) |
| shortform | `shortforms.seller_id BIGINT` → 쇼핑몰 UUID 기준 (T1) |

---

## 회신 체크리스트

- [ ] 팀 공통 규칙 T1~T7 동의
- [ ] common-module: order 패키지 PR 주체, 배포 일정
- [ ] product: 기본 옵션조합 여부, 배송비 정책 소유, 재고 API 초안
- [ ] coupon: 예약 3단계 API 초안, 부분 취소 시 복원 정책
- [ ] shop: shop 쿠폰 테이블 처리
- [ ] user: 배송지 API 응답 필드, 실명 제공 여부
- [x] auth: 탈퇴 이벤트 이름·토픽
- [ ] payment: READY 처리 방식, 이벤트 이름, 승인·취소 겹침 처리
