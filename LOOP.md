# LivePick AI Agent Development Loop (`order-service`)

## 1. 목적

AI Agent가 LivePick `order-service`의 개발 규칙(`AGENTS.md`)과 모듈별 레이어드 아키텍처(`presentation → application → domain`, 구현은 `infrastructure`)를 준수하면서 기능을 분석·구현하고, 빌드·테스트·계약 검증을 반복해 회귀 오류 없는 결과물을 만들도록 한다.

---

## 2. 전체 실행 루프

```text
[1. OBSERVE]
이슈 · 기존 코드 · Notion 설계서/명세서/로드맵 확인
        ↓
[2. PLAN]
이슈 단위 작업 범위 제한 (15~20파일, ±300~500줄) 및 구현 계획
        ↓
[3. DESIGN]
레이어드 계층 책임 · 트랜잭션 경계 · API/Kafka/DDL 정합성 점검
        ↓
[4. IMPLEMENT]
코드 + 단위/슬라이스 테스트 구현
        ↓
[5. TEST]
./gradlew clean test build 실행 및 통과 확인
        ↓
[6. VERIFY]
ApiResponse · ErrorCodeValidator · Outbox/Kafka · 멱등성·권한 검증
        ↓
    문제 발생?
     ↙     ↘
   YES      NO
    ↓        ↓
[7. FIX]  [8. DOCS SYNC & REVIEW]
원인 수정    Notion 동기화 · git diff 검토 · PR 초안 작성
    ↓        ↓
    └──→ 재검증 (TEST → VERIFY)
             ↓
          [COMPLETE]
```

---

## 3. 단계별 실행 규칙

### STEP 1. OBSERVE - 프로젝트 분석
코드를 수정하기 전에 반드시 확인한다.
* `AGENTS.md`, `LOOP.md`, `README.md`, `build.gradle`, `application.yaml`
* Notion `주문서비스개발` 하위 설계서·상세 명세서·로드맵
* 기존 `order`, `ordercoupon`, `ordercompensation`, `orderevent` 모듈 코드 및 테스트 코드 (`payment`는 읽기만)
* 현재 Git 브랜치(`develop` 기준 최신화 여부) 및 이슈 번호
* `docs/development_plan.md`에서 요청받은 항목(O-xx)의 초안·선행 작업·상태. 이슈가 아직 없으면 그 항목 하나만 발행하고 문서 표에 번호를 기록한다.

규칙:
1. 기존 코드를 충분히 읽기 전에 새 코드를 작성하지 않는다.
2. 문서에 정의되지 않은 비즈니스 정책을 추측해 구현하지 않는다. (먼저 질문)

### STEP 2. PLAN - 구현 계획
* 대상 파일(수정/신규)을 20개 이하, 추가+삭제 500줄 이하로 제한한다. 넘으면 구현 전에 PR stack 분할안을 제시한다.
* 범위를 벗어나는 불필요한 리팩터링을 섞지 않는다.
* DB 스키마 변경, PG 계약 변경, CI/CD 수정은 사전 승인을 받는다.

### STEP 3. DESIGN - 설계 검증
* `presentation`: Controller는 요청 검증(`@Valid`)·DTO 변환·응답 반환만 (비즈니스 로직·금액 계산 금지), Swagger 어노테이션은 `controller/docs`
* `application`: Service(`@Transactional` 경계, `order_outbox` 동시 저장), Facade(Service 3개 이상 조합, 외부 호출은 트랜잭션 밖), `client` 포트
* `domain`: 모델의 상태 전이(`markPaid`, `requestCancel`, `cancel` 등)와 금액 불변식, `repository` 인터페이스 (프레임워크 의존 금지)
* `infrastructure`: JPA Entity·매퍼·`RepositoryImpl`, Feign 어댑터, Kafka Producer/Consumer, 에러 코드 전파

### STEP 4. IMPLEMENT - 코드 구현
* Java 17, Spring Boot 4.0.9, JPA(MySQL `order_db`), Redis, Kafka, OpenFeign, `common-module` 사용
* `OrderErrorCode` / `PaymentErrorCode` (`^[A-Z]+\d{4}$`) 및 `BusinessException` 사용
* 민감 정보(비밀번호, PG Secret, JWT Secret, IP) 하드코딩 금지

### STEP 5. TEST - 테스트 실행
```bash
./gradlew clean test
./gradlew build
```
* 정상 입력, 경계값, 예외 상황, 동시성/멱등성, 권한 실패(`401`/`403`), Feign 실패 보상 경로를 검증한다.
* 실제로 실행해 통과를 확인하지 않은 테스트를 PASS로 보고하지 않는다.

### STEP 6. VERIFY - 계약 및 아키텍처 검증
1. **API 계약:** `ApiResponse`, HTTP 상태 코드, `ErrorCodeValidator` 규칙 일치 여부
2. **예약/결제 정합성:** 15분 TTL, PG `UNKNOWN` 시 자원 해제 금지, 부분 취소/환불 계산 검증
3. **Outbox / Kafka:** 비즈니스 데이터 변경과 `order_outbox` 저장의 단일 트랜잭션 커밋 및 `common-event` `EventEnvelope` 규격 준수 확인
4. **라우팅·인증:** 외부 API가 `/api/v1/orders/**`·`/api/v1/seller/shops/{shopId}/orders/**`인지, 내부 API가 `/internal/orders/**`인지, `X-Account-Id` 기반 소유권 검증이 있는지 확인
5. **메모리/의존성:** 384MB 컨테이너 제약에 불필요한 스타터·풀 설정이 없는지 확인

### STEP 7. FIX - 오류 수정 루프
* 스택 트레이스, 테스트 리포트, DB/Outbox 상태를 확인해 최소 범위만 수정한다.
* 통과를 위해 테스트나 어설션을 임의로 삭제·완화하지 않는다.
* 최대 3회 수정 후에도 해결되지 않으면 원인과 시도 내역을 보고하고 중단한다.

### STEP 8. DOCS SYNC & REVIEW - 문서 동기화 및 최종 검토
```bash
git status
git diff --check
git diff --stat
```
* 민감 정보·디버깅 코드 잔존 여부를 확인한다.
* Notion `주문서비스개발` 문서를 최신화하고, PR 초안(`Closes #이슈번호`)을 작성한다.
* PR 머지 후 코드리뷰로 수정된 트러블슈팅 내역을 Notion에 기록한다.

---

## 4. 작업 완료 보고 형식

### 작업 결과
* **작업 목표 / 이슈:**
* **구현 내용:**
* **수정 / 신규 파일:**

### 검증 결과
| 검증 단계 | 결과 | 비고 |
| --- | --- | --- |
| 컴파일 & 단위/슬라이스 테스트 | PASS / FAIL / NOT RUN |  |
| 빌드 (`./gradlew build`) | PASS / FAIL / NOT RUN |  |
| 계약·Outbox·보안 확인 | PASS / FAIL / NOT RUN |  |

### 최종 상태
* **COMPLETE / PARTIAL / BLOCKED / FAILED**
