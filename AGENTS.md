# 에이전트 작업 규칙

## 개발 순서

이 저장소는 사전 개발 문서 PR 리뷰 완료 후 기능 구현을 시작합니다. PR #3 (`feat/2-payment-jpa-entities`)는 결제 구조를 layered `payment/entity`, `payment/repository`로 바꾸고 단위 테스트를 추가한 뒤에만 merge할 수 있습니다. 일반 기능 구현은 문서 PR 및 PR #3 선행 조건이 충족된 뒤 진행합니다.

작업은 작은 이슈 단위로 진행하고, 요구사항과 API/DB/이벤트 계약을 먼저 확인합니다. 변경에는 단위 테스트를 포함하고 경계 조건, 권한, 중복 이벤트, 실패 보상을 검증합니다. PR은 15~20개 이하 파일, 약 300~500줄 이내를 목표로 나눕니다.

## 구조와 패키지

- Layered Architecture: `Controller -> Service -> Repository`; 의존 방향을 역전하지 않습니다.
- 기반 패키지는 `com.teamon5.livepick.{global,order,payment}`입니다. 도메인 계층 내부에서 `controller`, `service`, `repository`, `entity`, `dto`를 역할에 따라 둡니다.
- Controller는 HTTP 입출력/검증, Service는 유스케이스와 트랜잭션, Repository는 저장소 접근을 담당합니다. Controller에서 Repository를 직접 호출하지 않습니다.
- 공통 기능은 `common-module`의 `common-core`, `common-web`, `common-monitoring`을 재사용하고 중복 구현하지 않습니다.
- `ErrorCodeValidator`를 통과하도록 에러 enum 상수는 `UPPER_SNAKE_CASE`, `code()`는 `^[A-Z]+\d{4}$`를 따릅니다(예: `ORDER4040`, `PAYMENT4000`). 공통 `ApiResponse<T>`, `GlobalExceptionHandler`, `CursorResult`, `PageResult` 규약을 사용합니다.

## 제품 결정 가드레일 (OQ-1~OQ-6)

1. **경계:** order-service는 Order/Payment/Seller Order·Delivery instruction (`order_db`, 8083), product-service는 Product/Stock/Cart (`product_db`, 8088), shop-service는 Shop/Coupon (`shop_db`), user-service는 Auth/Member/Saved Delivery Address Book (`user_db`, 8085), notification-service는 Notifications (`notification_db`, 8084)를 소유합니다.
2. **주소:** 주소록 CRUD와 사용자당 최대 3개 제한, 기본 주소 삭제 불가는 user-service 책임입니다. 주문은 내부 주소 API로 배송지 정보를 가져와 불변 스냅샷을 저장합니다. UUID가 인라인 주소보다 우선하며 둘 다 없으면 기본 주소를 조회하고 없을 때 `ORDER4000`으로 거부합니다.
3. **DDL:** MySQL 8.0 기준 7개 표는 `docs/DB_SCHEMA.md` 초안입니다. Issue #2 API 명세(404)와 ERDCloud(`sfarAe2SEvbNkgNJn`, 자동 추출 불가) 접근 후 확정합니다. 한 shop의 배송비는 첫 order_item에만 기록하고 나머지는 0으로 하여 `orders.total_delivery_fee = SUM(order_items.delivery_fee)`를 보장합니다.
4. **PR #3 / 결제:** Toss Payments 사용. `READY` 및 예약 TTL은 15분입니다. 검증된 `/payments/fail`은 결제/거래를 FAILED로 기록하고 Order와 OrderItem을 즉시 CANCELED로 전환, `order.canceled` Outbox로 예약을 해제합니다. TTL 만료도 미승인 주문을 취소합니다. `UNKNOWN`은 PROCESSING/UNKNOWN으로 유지하고 PG 조정 전 자원을 해제하지 않습니다. 주문 항목 단위 부분 취소/환불을 허용합니다. 배송 중/완료 취소·반품은 판매자 승인, 반품 확인 후 환불합니다.
5. **예약 및 이벤트:** 주문 생성에서 ProductInternalClient 재고와 ShopInternalClient 쿠폰을 Feign 동기 예약하고 실패 시 즉시 release 보상합니다. 결제 확인/취소 및 CART 항목 정리는 Outbox→Kafka로 처리합니다. 바로 구매 항목은 장바구니에 들어가지 않습니다. `order.created`는 알림/감사 전용이며 예약하지 않습니다. `common-event` 출시 전에는 JSON Envelope를 String으로 직렬화합니다.
6. **통계 및 탈퇴:** 판매자 매출 집계 API는 추가하지 않고 `order.paid`, `order.canceled` 원천 이벤트만 발행합니다. `auth.user.soft-deleted`는 CREATED 미결제 주문을 멱등 취소하고 예약을 해제하며, 활성 운영 주문 테이블의 불필요한 수령인/프로필 PII를 즉시 마스킹 또는 삭제합니다. 법정 거래기록과 최소 식별정보만 접근 제한된 별도 보관소에 기록 범주별 법정기간 보관하고 만료 시 별도 사본도 삭제/비식별화합니다: 계약·청약철회 5년, 대금결제·재화공급 5년, 소비자 불만·분쟁처리 해당 시 3년. 필드별 범위와 범주별 기간은 구현 전 법무/개인정보 확인이 필요합니다.

## 보안과 품질

- 비밀번호, 토큰, API 키, 개인 IP 등 비밀정보를 코드·문서·로그에 하드코딩하지 않습니다. 설정은 환경/비밀 저장소를 사용합니다.
- Snyk 검사는 사용자가 요청한 경우에만 실행합니다.
- 상태 변경은 허용 전이와 권한을 검증하고, 외부 연동 실패와 재시도/멱등성을 테스트합니다.
- DDL/API/이벤트 계약 변경은 관련 문서를 함께 갱신하고 리뷰 가능한 크기로 커밋합니다.
