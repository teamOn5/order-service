# order-service

MSA 프로젝트(teamOn5)의 ORDER 서버. Java + Spring Boot, 모듈별 레이어드 아키텍처.
주문 생성·조회·취소·배송 상태를 담당하고, 재고·쿠폰은 동기 Feign으로 예약하며, 결제와는 Outbox + Kafka 이벤트로만 통신한다.
같은 저장소의 `payment` 모듈(결제, 토스페이먼츠)도 같은 담당이 개발한다. order와 같은 모듈별 레이어드 구조이고, order와는 Outbox + Kafka 이벤트로만 통신한다.

## 상세 문서

작업과 관련된 문서를 먼저 읽는다.

| 문서 | 내용 | 읽어야 할 때 |
|---|---|---|
| [AGENTS.md](AGENTS.md) | 라우팅·인프라, 패키지 구조, 모듈 경계, 확정 비즈니스 정책(4-0 주문·결제 흐름), 미결정 정책 | 모든 작업 전 (반드시) |
| [LOOP.md](LOOP.md) | 분석 → 계획 → 구현 → 테스트 → 검증 루프, 완료 보고 형식 | 기능 구현을 시작할 때 |
| [docs/development_plan.md](docs/development_plan.md) | 개발 단계별 이슈 백로그(O-xx)와 이슈 초안 | 이슈 발행·작업 시작 요청을 받았을 때 |
| [docs/payment_development_plan.md](docs/payment_development_plan.md) | 결제 백로그(P-xx)와 이슈 초안, 결정 필요 항목 | 결제 작업 요청을 받았을 때 |
| [docs/code-style.md](docs/code-style.md) | 포맷, import, 주석, 테스트 작성 규칙 | 코드나 테스트를 작성·수정할 때 |
| [docs/convention.md](docs/convention.md) | API 경로, 에러 코드, FeignClient, Kafka·Outbox, 동시성 | API·예외·통신·저장소 작업 |
| [docs/common-module.md](docs/common-module.md) | common-core/web/monitoring/event 클래스와 규칙 | 공통 모듈 클래스를 쓰거나 설정을 추가할 때 |
| [docs/git-workflow.md](docs/git-workflow.md) | 이슈 발행, 브랜치, 커밋 메시지, 커밋 전 검수, PR 템플릿, CI/CD | 이슈·커밋·push·PR을 요청받았을 때 (반드시) |
| [docs/order_db_ddl.sql](docs/order_db_ddl.sql) | order 모듈 테이블 DDL 기준 | 엔티티·저장소 작업 |
| [docs/order_event_contract.md](docs/order_event_contract.md) | 발행·수신 이벤트 payload와 시나리오 | Kafka·Outbox 작업 |
| [docs/payment_db_ddl.sql](docs/payment_db_ddl.sql) | payment 모듈 테이블 DDL 기준 | 결제 엔티티·저장소 작업 |
| [docs/payment_api_spec.md](docs/payment_api_spec.md) | 결제 API 경로·요청·응답·에러 코드, 토스 결제위젯 흐름 | 결제 API 작업 |
| [docs/payment_event_contract.md](docs/payment_event_contract.md) | payment 수신·발행 이벤트 payload와 처리 규칙 | 결제 Kafka·Outbox 작업 |
| [docs/team_requests.md](docs/team_requests.md) | 타 서비스 담당자 요청(선행 작업 ID) | 외부 연동 작업, 선행 확인 |

## 빌드 및 실행

```bash
./gradlew build        # Windows: gradlew.bat build
./gradlew test
./gradlew bootRun
```

- 공통 모듈을 GitHub Packages에서 받으므로 `gradle.properties`에 `githubUsername`, `githubToken`이 있어야 한다. 이 파일은 `.gitignore` 대상이므로 절대 커밋하지 않는다.
- 접속 정보는 환경변수로 받는다: `SPRING_DATASOURCE_*`, `SPRING_DATA_REDIS_*`, `SPRING_KAFKA_BOOTSTRAP_SERVERS`, `EUREKA_CLIENT_SERVICEURL_DEFAULTZONE`
- 테스트는 `test` 프로필(`src/main/resources/application-test.yaml`)로 외부 인프라 없이 컨텍스트를 띄운다.
- 통합·동시성 테스트(`MySqlIntegrationTest` 상속)는 Testcontainers로 MySQL을 띄우므로 `./gradlew test` 전에 Docker가 켜져 있어야 한다.
- CI(`.github/workflows/ci.yml`)는 push/PR마다 `./gradlew clean build`를 실행한다.
- 로컬 개발: `.env.example`을 `.env`로 복사하고 `docker compose -f docker-compose-local.yml up -d`로 MySQL·Redis·Kafka를 띄운다. MySQL은 처음 뜰 때 `docs/order_db_ddl.sql`, `docs/payment_db_ddl.sql`로 테이블을 만든다(DDL을 바꾸면 `down -v`로 볼륨을 지우고 다시 띄운다). 앱은 `spring.config.import`로 루트의 `.env`를 읽는다. `.env`는 커밋하지 않는다.
- 운영·dev DB 스키마는 앱이 기동할 때 Flyway(`src/main/resources/db/migration`)로 맞춘다. 스키마를 바꾸면 `docs` DDL과 새 마이그레이션 파일을 함께 추가한다. `test` 프로필(H2)은 Flyway를 끈다.
- 운영 배포 compose(`docker-compose.prod.yml`)는 O-03에서 추가한다.

## 기술 스택

| 항목 | 값 |
|---|---|
| Java | 17 (toolchain) |
| Spring Boot | 4.0.9 |
| Spring Cloud | 2025.1.4 (Eureka Client, OpenFeign) |
| 빌드 | Gradle, Groovy DSL |
| Web | webmvc, validation, springdoc-openapi |
| 저장소 | JPA (MySQL `order_db`), Redis |
| 메시징 | spring-boot-starter-kafka, common-event |
| 기타 | Lombok |

## 패키지 구조

기본 패키지 `com.teamon5.livepick`. 모듈 목록, 모듈 내부 구조, 레이어 규칙은 [AGENTS.md 2장](AGENTS.md#2-아키텍처--패키지-구조-모듈별-레이어드-아키텍처)을 따른다.

- `order`, `ordercoupon`, `ordercompensation`, `orderevent`, `payment` 모듈, 각 모듈은 `presentation → application → domain`, 구현은 `infrastructure`
- `application/port/in`, `application/port/out`을 만들지 않는다. order·payment 모듈을 헥사고날로 만들지 않는다.
- 모듈과 하위 패키지는 실제 코드를 처음 추가하는 이슈에서 만든다. 빈 패키지와 `.gitkeep`을 미리 만들지 않는다.

## 핵심 규칙 요약

- 응답은 `ApiResponses`로 만든 `ResponseEntity<ApiResponse<T>>`, 예외는 `BusinessException` + `OrderErrorCode`(`ORDER4040` 형식)를 쓴다.
- 외부 경로는 `/api/v1/orders/**`, `/api/v1/seller/shops/{shopId}/orders/**`, 내부 경로는 `/internal/orders/**`다. 서비스 ID prefix를 붙이지 않는다.
- 주문 소유자는 `X-Account-Id`(계정 UUID)로 확인한다.
- 클라이언트가 보낸 가격을 믿지 않는다. 금액은 서버에서 상품 조회 결과로 계산한다.
- 상태 변경과 이벤트는 같은 트랜잭션에서 `order_outbox`에 저장한다. 직접 Kafka로 보내지 않는다.
- order는 스스로 취소·만료를 확정하지 않는다. 확정은 payment 이벤트를 받은 뒤에만 한다. ([AGENTS.md 4-0](AGENTS.md))
- `AGENTS.md` 4-1 미결정 정책(부분 취소 배분 등)은 추측해서 구현하지 않는다.
- order와 payment는 서로의 service·repository·entity를 import하지 않고, 두 모듈의 테이블을 한 트랜잭션에서 함께 수정하지 않는다. 필요한 정보는 이벤트로 주고받는다.
- 코드 포맷은 Google Java Style을 따른다(공백 2칸, 100자, 와일드카드 import 금지).

## 코드 규칙

- 요청하지 않은 기능을 추가하지 않는다. 지금 작업에서 쓰지 않는 파일·클래스·인터페이스를 미리 만들지 않는다.
- 단일 책임 원칙을 따른다. 권한 확인, 조회, 변환처럼 성격이 다른 일이 한 메서드에 섞이면 메서드를 나눈다.
- 테스트를 작성하고(JUnit 5 + AssertJ, 메서드명은 한글 + 언더스코어), 기존 테스트가 깨지지 않게 한다.
- 생성·상태 변경 작업은 동시성 테스트를 반드시 추가한다. ([convention.md](docs/convention.md#동시성))
- API를 구현하면 루트의 `http/` 폴더에 Controller 단위 `.http` 파일(정상 요청과 주요 오류 케이스)을 함께 만든다.
- 주석은 **왜**가 필요한 곳에만 쓴다. AI 작성 흔적, 이모지, 장식용 주석을 남기지 않는다.
- TODO / FIXME를 새로 넣지 않는다. 이미 있는 것은 개발자 승인 없이 삭제하거나 수정하지 않는다.

## 도메인 모델 규칙

- VO는 정규식이나 여러 필드가 얽힌 규칙(예: 금액 합계 관계)이 있을 때만 만든다. 단순 길이·null·범위 검증은 정적 팩토리에서 하고 `BusinessException`을 던진다.
- 엔티티는 `@Builder` 없이 정적 팩토리(`create`, 복원 `restore`)로 생성한다. DTO에는 빌더를 허용한다.
- 외부에 노출되는 식별자(API, 이벤트, 타 서비스 호출)는 UUID, 내부 DB 기본 키(`Long id`)는 밖으로 드러내지 않는다.
- JPA 연관관계를 쓰지 않는다. 같은 서비스 안의 참조도 ID로만 한다.

## 작업 원칙 (Claude)

- 작업을 시작하기 전에 `git fetch`로 최신 `develop`을 확인한다. 작업 브랜치가 뒤처져 있으면 먼저 알린다.
- 이슈는 개발자가 요청한 백로그 항목 하나만 발행한다. ([git-workflow.md](docs/git-workflow.md#이슈))
- 구현 전에 작업 범위와 변경 계획을 간단히 설명한다. 요구사항이 불명확하면 선택지(추천안 먼저)로 질문한다.
- 명세대로 구현하면 데이터 정합성 문제가 생기는 경우는 그대로 구현하지 말고 먼저 알린다.
- 다른 저장소를 참고하라고 하면 구현 방식만 참고한다. 패키지 구조, 이름, 레이어 배치는 이 문서와 AGENTS.md를 따른다.
- 프로젝트나 공통 모듈에 없는 클래스, 메서드, 라이브러리를 쓰지 않는다.
- 실행하지 않은 테스트를 실행했다고 보고하지 않는다. 테스트가 실패하면 삭제하거나 우회하지 않는다.
- **Git commit, push, PR 생성, merge는 개발자가 명시적으로 요청할 때만 한다.**
