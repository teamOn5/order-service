# Layered Architecture 이슈 로드맵

우선순위는 P0(기반/차단), P1(핵심 기능), P2(운영 완성)입니다. DB 초안은 Issue #2 명세/ERD 접근 및 오너 검토 전 Draft pending access 상태입니다. 본 문서 PR 리뷰와 PR #3 선행 조건 이전에는 일반 기능 구현을 시작하지 않습니다.

## ORDER-01 — 기반 구조 및 공통 규약 (P0)

- **의존성:** 문서 PR 승인.
- **범위:** `com.teamon5.livepick.{global,order,payment}` layered 패키지, 설정, 공통 응답/예외 연동, 환경별 서비스 연결 설정.
- **완료 기준:** Controller-Service-Repository 경계 준수, 비밀정보 하드코딩 없음, 공통 응답 계약 문서화.
- **테스트:** 컨텍스트 로딩, 공통 예외/응답 직렬화 단위 테스트.

## ORDER-02 — PR #3 결제 엔티티 layered 전환 및 테스트 (P0, merge blocker)

- **의존성:** PR #3 `feat/2-payment-jpa-entities` 존재.
- **범위:** 헥사고날 결제 엔티티 구조를 `payment/entity`, `payment/repository`로 변환하고 누락 테스트 작성.
- **완료 기준:** 기존 기능 보존, layered 규칙/공통 ErrorCode 적용, 리뷰 반영 완료. **이 작업과 단위 테스트 추가는 PR #3 merge 전 필수**입니다.
- **테스트:** Entity 매핑, repository 동작, 상태/금액 제약 단위 테스트.

## ORDER-03 — 도메인 및 DDL 확정 (P0)

- **의존성:** ORDER-01, Issue #2/ERD 접근과 도메인 오너 리뷰.
- **범위:** 7개 테이블과 인덱스/제약 검토, 주문/항목/배송/결제 도메인 및 Repository 구현.
- **완료 기준:** 임시 DDL을 승인 스키마로 교체하고 shop별 배송비 first-item 배분 불변식 반영.
- **테스트:** JPA 매핑 및 MySQL 통합 테스트, 배송비 합계 제약 테스트.

## ORDER-04 — 주문 생성과 예약 보상 (P1)

- **의존성:** ORDER-01, ORDER-03.
- **범위:** 주소 UUID/인라인/기본 주소 우선순위, 불변 배송 스냅샷, Product/Shop Feign 예약 및 즉시 release 보상.
- **완료 기준:** 예약 하나라도 실패하면 기존 예약을 보상 해제, `order.created`는 알림/감사 전용.
- **테스트:** 주소 기본값 없음 `ORDER4000`, UUID 우선, 예약 성공/실패/보상, 중복 키.

## ORDER-05 — Buyer 주문 조회 (P1)

- **의존성:** ORDER-04.
- **범위:** 내 주문 목록/상세 커서 조회와 주문 항목 스냅샷 응답.
- **완료 기준:** 소유권 확인, 안정된 커서 정렬 및 공통 `CursorResult`/`PageResult` 적용.
- **테스트:** 다른 사용자 차단, 커서 경계/정렬, 빈 페이지.

## ORDER-06 — Toss 결제 생명주기 (P1)

- **의존성:** ORDER-02, ORDER-03, ORDER-04.
- **범위:** ready/confirm/fail, PG 검증, 15분 TTL, 상태조회, 부분 취소 거래 기록.
- **완료 기준:** 검증된 fail은 Payment/Transaction FAILED 기록 후 Order/OrderItem 즉시 CANCELED 및 취소 Outbox; TTL 미승인 취소; `UNKNOWN`은 조정 전 자원 유지.
- **테스트:** 정상 승인, 위조/미소유 요청, 실패 즉시 취소, 중복 콜백, UNKNOWN, 만료 경계.

## ORDER-07 — Transactional Outbox 발행기 (P1)

- **의존성:** ORDER-03.
- **범위:** 같은 트랜잭션에 이벤트 기록, 발행 재시도, JSON Envelope 직렬화.
- **완료 기준:** `order.paid`, `order.canceled`와 알림/감사 `order.created` 발행; Kafka 전송 실패에도 이벤트 유실 없음.
- **테스트:** 원자성, 재시도, 중복 발행 허용, Envelope 호환성.

## ORDER-08 — Kafka 소비·멱등성·DLQ (P1)

- **의존성:** ORDER-07.
- **범위:** `processed_events` 멱등 소비, `auth.user.soft-deleted` 반영, retry/backoff, DLQ.
- **완료 기준:** 같은 eventId 중복 효과 없음, 비재시도 오류 및 재시도 소진 이벤트 DLQ 분리.
- **테스트:** 중복, 재시도, DLQ, 재처리, 동시 소비 경쟁.

## ORDER-09 — 15분 예약 만료 (P1)

- **의존성:** ORDER-04, ORDER-06, ORDER-07.
- **범위:** READY 미승인/미확정 TTL 탐지, 안전한 주문 취소, Outbox를 통한 재고·쿠폰 release.
- **완료 기준:** 15분 경과 주문만 멱등 취소. PG `UNKNOWN`이면 reconciliation 끝날 때까지 만료 취소/자원 해제를 보류.
- **테스트:** 만료 직전/경계/이후 승인 경쟁, 중복 스케줄 실행, UNKNOWN 보류.

## ORDER-10 — 판매자 주문·배송 및 부분 취소/반품 (P1)

- **의존성:** ORDER-03, ORDER-06.
- **범위:** shop 소유 주문 조회/승인, 배송 정보, 취소 승인, 반품 승인/확인, 항목 단위 PG 환불.
- **완료 기준:** IN_DELIVERY/DELIVERED 환불은 판매자 승인과 반품 확인 후에만 허용.
- **테스트:** 타 shop 접근 차단, 상태 전이, 부분합/중복 환불, 반품 흐름.

## ORDER-11 — 탈퇴 및 개인정보 분리 보존 (P1, 정책 게이트)

- **의존성:** ORDER-08, 기록 범주별 필드 범위/기간에 대한 법무·개인정보 확인.
- **범위:** soft-delete 소비 시 CREATED 미결제 주문 취소 및 예약 해제; 활성 운영 테이블의 불필요한 수령인/프로필 PII 즉시 마스킹·삭제; 법정 거래기록과 최소 식별정보를 제한된 별도 보관소에 범주별 보존하고 만료 시 사본 삭제/비식별화.
- **완료 기준:** 계약·청약철회 5년, 대금결제·재화공급 5년, 소비자 불만·분쟁처리 해당 시 3년의 분리 보존 정책 반영. 구체 필드 범위와 기록별 기간은 **법무 확인 필요**이며 확인 전 구현하지 않습니다. 무관한 프로필 데이터는 보관하지 않습니다.
- **테스트:** 중복 이벤트, 미결제 주문 release, 활성 데이터 즉시 PII 마스킹, archive 접근 격리, 승인된 필드 범위 및 retention job 검증.

## ORDER-12 — 관측성 및 운영 준비 (P2)

- **의존성:** ORDER-01~11.
- **범위:** 공통 monitoring, correlation ID, 민감정보 제거 로그, 대시보드/알림과 장애 대응 절차.
- **완료 기준:** Outbox 지연, DLQ 적체, PG UNKNOWN/TTL backlog 관측 가능; 운영 절차 리뷰.
- **테스트:** 메트릭/로그 민감정보 점검, 알림 임계치 및 장애 시나리오 검증.

## PR 운영 기준

PR은 15~20개 파일, 약 300~500줄 이내로 나누고 검증 결과와 이슈 참조를 기재합니다. 각 이슈는 unit test를 필수로 포함하며 DB/Kafka/Feign 경계에는 필요한 통합 테스트를 더합니다. Snyk는 요청이 있을 때 실행합니다.
