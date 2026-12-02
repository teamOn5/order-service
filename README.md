# order-service

TeamOn5 LivePick 주문 서비스 사전 개발 문서입니다. 구현 전에 설계와 계약을 검토하고, 아래 문서와 [공식 Notion 작업공간](https://app.notion.com/p/1db21e94b7978060939deecae82f8cac)을 기준으로 이슈를 진행합니다.

## 서비스 개요

`order-service`는 주문, 결제, 판매자 주문 및 배송 지시를 담당합니다. 주문 생성 시 상품 재고와 쿠폰을 동기 예약하고, 결제 승인·취소 및 장바구니 정리는 Transactional Outbox와 Kafka로 전달합니다. 판매자 매출 집계 API는 제공하지 않고 `order.paid`, `order.canceled` 원천 이벤트만 발행합니다.

| 서비스 | 소유 도메인 | DB | 포트 |
|---|---|---|---:|
| order-service | Order, Payment, Seller Order/Delivery instruction | order_db | 8083 |
| product-service | Product, Stock, Cart | product_db | 8088 |
| shop-service | Shop, Coupon | shop_db | 미확정 |
| user-service | Auth, Member, Saved Delivery Address Book | user_db | 8085 |
| notification-service | Notifications | notification_db | 8084 |

## 아키텍처와 기술

Spring Boot / Java / Gradle 기반 Layered Architecture (`Controller - Service - Repository`)를 `com.teamon5.livepick.{global,order,payment}` 아래 구성합니다. 데이터베이스 기준은 MySQL 8.0, 이벤트 전송은 Apache Kafka이며 외부 PG는 Toss Payments입니다. 공통 기반은 `common-module`의 `common-core`, `common-web`, `common-monitoring`입니다. API 응답은 `ApiResponse<T>`를 사용하고 공통 예외 처리는 `GlobalExceptionHandler`가 맡습니다. 목록 결과는 필요한 경우 `CursorResult`, `PageResult`를 사용합니다.

## 확정 정책

- 저장 배송지는 user-service 소유이며 사용자당 최대 3개, 기본 주소 삭제 불가입니다. 주문은 주소 UUID를 조회하거나 기본 주소를 불러와 주문 시점의 불변 배송지 스냅샷을 저장합니다. 주소 UUID와 인라인 주소가 함께 오면 UUID가 우선입니다.
- `POST /api/v1/orders`는 ProductInternalClient 재고 및 ShopInternalClient 쿠폰을 동기 예약합니다. 이후 실패하면 즉시 보상 release 합니다. 장바구니 정리는 `CART` 구매분만 대상으로 하며 바로 구매 항목은 장바구니에 들어가지 않습니다.
- 결제 대기 `READY`/예약 TTL은 15분입니다. 인증된 소유자와 서버 측 PG 상태(또는 서명 웹훅)로 확인된 `/payments/fail`은 결제/거래를 `FAILED`로 기록하고 Order/OrderItem을 즉시 `CANCELED`로 전환해 `order.canceled` Outbox로 예약을 해제합니다. TTL 만료도 미승인 주문을 취소합니다. PG `UNKNOWN`이면 `PROCESSING`/`UNKNOWN`을 유지하고 조정 전까지 리소스를 보유합니다.
- 배송 중/배송 완료의 취소·반품은 판매자 승인 및 반품 확인 후 환불합니다. 부분 취소·환불은 주문 항목 단위로 허용합니다.
- `auth.user.soft-deleted` 수신 시 미결제 `CREATED` 주문을 멱등 취소하고 예약을 해제하며, 활성 운영 주문 데이터의 불필요한 수령인/프로필 PII를 즉시 마스킹/삭제합니다. 법정 거래기록과 최소 식별정보만 별도 제한 저장소에 범주별 보관 후 만료 시 삭제/비식별화합니다(계약·청약철회 5년, 대금결제·재화공급 5년, 소비자 불만·분쟁처리 해당 시 3년). 필드 범위와 기록별 기간은 구현 전 법무 확인이 필요합니다.
- Issue #2 Notion 명세(페이지 `14079de828af829b9c3f81ecaf5a1c37`)는 404이고 ERDCloud `sfarAe2SEvbNkgNJn`은 자동 추출되지 않았습니다. 따라서 DB DDL은 기능명세 시트와 PR #3을 기준으로 작성한 **접근 대기 중 초안**입니다.
- PR #3 `feat/2-payment-jpa-entities`는 merge 전에 layered `payment/entity`, `payment/repository` 구조로 전환하고 단위 테스트를 추가해야 합니다.

## 개발 이슈

| 이슈 | 요약 |
|---|---|
| ORDER-01 | 도메인·공통 응답 기반 및 프로젝트 골격 |
| ORDER-02 | 결제 엔티티 layered 전환 및 PR #3 테스트 (merge 전 필수) |
| ORDER-03 | 주문·배송·결제 DDL 확정 및 Repository |
| ORDER-04 | 주소 스냅샷 및 주문 생성·예약 보상 |
| ORDER-05 | 주문 조회·커서 페이지 API |
| ORDER-06 | Toss 결제 준비·승인·실패·취소 |
| ORDER-07 | Outbox 발행기 및 이벤트 봉투 |
| ORDER-08 | 결제·취소 Kafka 소비자와 멱등성 |
| ORDER-09 | TTL 만료 취소 및 예약 해제 |
| ORDER-10 | 판매자 주문·배송 및 부분 취소/반품 |
| ORDER-11 | 사용자 탈퇴 처리와 법정 기록 분리 보존 |
| ORDER-12 | 관측성, 통합 검증, 운영 문서 |

## 문서

- [Notion 원본 작업공간 — 주문서비스개발](https://app.notion.com/p/1db21e94b7978060939deecae82f8cac)

### 확정본 Notion 문서

| Notion 정본 | 레포 문서 |
|---|---|
| [요구사항 분석 · 기능 제안서 · API/Kafka/DB 설계](https://app.notion.com/p/42921e94b79781ea8435e1b4be730583) | [API 명세](docs/API_SPEC.md), [Kafka 이벤트](docs/KAFKA_EVENTS.md), [DB 스키마 초안](docs/DB_SCHEMA.md) |
| [상세 기능 명세서](https://app.notion.com/p/42921e94b7978115a551c0eb9f6f1c23) | [API 명세](docs/API_SPEC.md), [DB 스키마 초안](docs/DB_SCHEMA.md) |
| [레이어드 이슈 로드맵](https://app.notion.com/p/42921e94b79781498be2da6ebdf0780f) | [LAYERED_ISSUE_ROADMAP.md](docs/LAYERED_ISSUE_ROADMAP.md) |
| [개발 규칙 & PR 코드리뷰 트러블슈팅](https://app.notion.com/p/42921e94b797816da00bf3be8e0ff6ac) | [AGENTS.md](AGENTS.md) |

### 보조 참고

- [AGENTS.md — order-service AI Agent Development Loop & 규칙](https://app.notion.com/p/42921e94b79781c38ceadf2931fea53f) · 에이전트 루프 참고용

### 레포 문서

- [API 명세](docs/API_SPEC.md)
- [Kafka 이벤트 명세](docs/KAFKA_EVENTS.md)
- [DB 스키마 초안](docs/DB_SCHEMA.md)
- [계층형 이슈 로드맵](docs/LAYERED_ISSUE_ROADMAP.md)
- [에이전트 개발 규칙](AGENTS.md)

## 사전 개발 상태

이 문서는 개발 전 기준입니다. DB 스키마 초안은 Issue #2 명세와 ERD 접근 및 담당자 검토 후 확정해야 합니다. PR #3 선행 작업과 본 문서 PR 검토가 끝나기 전에는 일반 기능 구현을 시작하지 않습니다.
