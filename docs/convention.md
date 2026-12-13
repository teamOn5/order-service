# API · 에러 · 통신 규칙

## REST API

- RESTful로 설계하고, 리소스 이름은 복수형 명사를 쓴다. JSON 필드는 camelCase다.
- 응답은 `ApiResponses`로 만든 `ResponseEntity<ApiResponse<T>>`를 반환한다. 그래야 HTTP 상태 코드와 body의 `status`가 일치한다.
- 페이지네이션: 페이지 번호는 0부터, 기본 크기는 20. `PageConstants`를 쓰고 `PageResult`/`CursorResult`로 반환한다.
- springdoc api-docs 경로: `/api/order/v3/api-docs`

### 경로 규칙

Gateway는 아래 경로를 prefix 제거 없이 그대로 order-service로 보낸다. 컨트롤러에 서비스 ID prefix를 붙이지 않는다.

| 구분 | 경로 | Controller 예 |
|---|---|---|
| 구매자 | `/api/v1/orders/**` | `OrderController` |
| 판매자 | `/api/v1/seller/shops/{shopId}/orders/**` | `SellerOrderController` |
| 내부(서비스 간) | `/internal/orders/**` | `InternalOrderController` |

- 판매자, 내부 API는 Controller를 분리한다. 모두 각 모듈의 `presentation/controller`에 둔다.
- 내부 API는 버전 없이 `/internal/{리소스}/**`를 쓴다. Gateway 라우트에 넣지 않으므로 외부에 노출되지 않는다.
- 결제 API(`/api/v1/payments/**`)는 payment 모듈의 `PaymentController`에 둔다. 세부 경로는 [payment_api_spec.md](payment_api_spec.md)를 따른다.

### 인증 헤더

- 구매자 식별은 Gateway가 넣는 `X-Account-Id`(계정 UUID)로 한다. 없으면 401(`COMMON4010`).
- 헤더 검증은 common-auth 필터가 컨트롤러보다 먼저 한다. 설정은 `application.yaml`의 `common.auth`다.
  - `X-Internal-Token`: Gateway(또는 서명한 서비스)를 거친 요청인지 확인한다. 모드는 `COMMON_AUTH_INTERNAL_TOKEN_MODE`(`OFF`/`LOG`/`ENFORCE`, 기본 `LOG`), 키는 조직 시크릿 `INTERNAL_TOKEN_SECRET`이다. `ENFORCE`에서는 서명 없는 직접 호출이 401이다.
  - 경로 규칙: `/internal/**` 누구나, `/api/v1/seller/**` `SELLER`·`MANAGER`(아니면 403 `COMMON4030`), 나머지 `/api/v1/**` 로그인 필요(없으면 401 `COMMON4010`). 위에서부터 처음 맞는 규칙 하나만 적용하므로 넓은 경로를 아래에 둔다.
  - 컨트롤러는 `@RequestHeader("X-Account-Id")`를 그대로 쓴다. Swagger에서 계정 헤더를 직접 넣어 테스트하기 위해서다.
  - 다른 서비스를 부르는 Feign 클라이언트는 `url` 없이 서비스 이름으로 선언한다. common-auth가 현재 사용자 계정·역할로 서명을 붙인다. 외부 API(토스)는 RestClient라 서명하지 않는다.
- 주문 소유자가 아니면 404로 응답한다. 다른 사람 주문의 존재 여부를 드러내지 않기 위해서다.

### 판매자 API 권한 확인

- 판매자 API는 조회와 상태 변경(취소, 배송 상태 변경) 모두 shop-service로 쇼핑몰 관리자인지 확인한 뒤 처리한다. 조회 결과에 수령인 정보가 있어 다른 쇼핑몰 주문을 볼 수 없게 하기 위해서다.
  - 역할 값은 문자열로 받고, 역할이 있으면 허용한다(shop-service `OWNER/STAFF`, live `OWNER/MEMBER`로 이름이 다르다).
  - shop-service가 403·404로 응답하면 403(`COMMON4030`), 그 외 오류는 502(`COMMON5020`)로 응답한다.
  - 권한 확인은 Facade 흐름의 맨 앞에서 하고, 외부 호출이므로 락과 트랜잭션 밖에서 한다.
  - `local` 프로필에서는 항상 `OWNER`를 반환하는 구현을 쓴다(`@Profile("local")`, 실제 구현은 `@Profile("!local")`).

### 중복 요청 방지 (Idempotency-Key)

- 주문 생성은 `Idempotency-Key` 헤더를 필수로 받는다. `(account_uuid, idempotency_key)` 유니크 제약으로 막는다.
- 같은 키로 다시 오면 새 주문을 만들지 않고 기존 주문을 반환한다. 재고·쿠폰 예약도 다시 하지 않는다.

## 주문 생성 흐름 규칙

- 클라이언트가 보낸 가격·할인액을 믿지 않는다. 상품·쿠폰 조회 결과로 서버에서 계산한다.
- 외부 호출(상품 조회, 재고·쿠폰 예약)은 트랜잭션 밖에서 하고, 주문 저장과 Outbox 저장은 마지막에 한 트랜잭션으로 한다.
- 예약 뒤 실패하면 이미 성공한 예약을 동기 `release`로 되돌린다. 되돌리기도 실패하면 `order_compensations`에 기록하고 재시도한다. ([AGENTS.md 4-0](../AGENTS.md) 1-1, 1-2)

## 동시성

조회한 값으로 판단한 뒤 저장하는 규칙(중복 생성, 상태 전이)은 동시 요청에서 깨질 수 있다. `@Transactional`만으로는 막을 수 없다.

- 중복 생성은 DB 유니크 제약으로 막고, 제약 위반을 409 또는 기존 결과 반환으로 바꾼다.
- 상태 전이는 현재 상태를 조건으로 거는 UPDATE(`WHERE status = ?`)나 낙관적 락(`@Version`)으로 한쪽만 성공하게 한다.
- 락이 필요하면 대상 단위 Redis 락을 쓰고, 락 안에서 트랜잭션을 열고 커밋한 뒤에 푼다. 락에는 TTL과 토큰을 두고, 못 잡으면 409로 응답한다. 외부 호출(Feign)은 락 밖에서 한다.
- 생성·상태 변경 작업에는 아래 중 해당하는 동시성 테스트를 반드시 추가한다. 작성 방법은 [code-style.md](code-style.md#동시성-테스트)에 있다.

| 항목 | 확인할 것 | 예 |
|---|---|---|
| 중복 제출 | 같은 요청이 동시에 여러 번 와도 하나만 생성 | 같은 멱등키 주문 생성, 취소 버튼 연타 |
| 상태 전이 경합 | 서로 다른 전이가 동시에 일어나면 한쪽만 성공 | 결제 승인과 취소 요청, 취소와 배송 시작 |
| 중복 수신 | 같은 이벤트가 두 번 와도 상태 전이·Outbox 저장은 한 번 | `PaymentApproved` 재전송 |
| 보상 처리 | 예약 뒤 내부 저장이 실패하면 예약을 되돌림 | 쿠폰 예약 실패 시 재고 해제 |
| 스케줄러 중복 실행 | 여러 인스턴스가 같은 건을 동시에 잡아도 한 번만 처리 | Outbox 릴레이, 보상 재시도 |

## 에러 처리

- 비즈니스 예외는 항상 `BusinessException`을 쓴다.
- 모듈 전용 에러는 모듈별 enum(`ErrorCode` 구현)에 정의한다. 처음 필요할 때 그 모듈의 `domain/exception` 패키지에 만든다.
  - 이름: `OrderErrorCode`, `OrderCouponErrorCode`, `OrderCompensationErrorCode`, `OrderEventErrorCode`
  - 상수명: 대문자 SNAKE_CASE
  - 코드: `ORDER` + HTTP 상태 3자리 + 순번 1자리. 예: `ORDER4040`(NOT_FOUND), `ORDER4090`(CONFLICT)
  - 모듈별 enum이 모두 `ORDER` 접두어를 쓰므로 순번 대역을 나눈다: `order` 0~19, `ordercoupon` 20~29, `ordercompensation` 30~39, `orderevent` 40~49. 예: `ORDER40020`, `ORDER40930`
  - 코드는 order 모듈 전체에서 중복되지 않게 이어 쓴다. payment 모듈은 `PAYMENT` 접두사를 쓴다.
  - 테스트에서 `ErrorCodeValidator.validate(OrderErrorCode.values())`로 검증한다.
- `detail`은 로그용이다. 사용자 응답에는 `errorCode.message()`가 쓰인다.
- 잘못된 입력, 권한, 외부 서비스 오류 같은 공통 상황에는 `CommonErrorCode`를 쓴다.

## 내부 API / FeignClient

- `@EnableFeignClients`는 `OrderServiceApplication`에 선언한다.
- 외부 서비스 호출은 `application/client`에 인터페이스(예: `StockClient`, `CouponClient`)를 두고, Service는 이 인터페이스에만 의존한다.
- FeignClient(`@FeignClient` 인터페이스)와 이를 감싸 `application/client` 인터페이스를 구현하는 어댑터는 `infrastructure/client`에 둔다.
- 호출 대상은 Eureka 서비스 이름으로 지정한다. 예: `@FeignClient(name = "product-service")`
- 호출 경로는 대상 서비스의 내부 API다. 경로와 응답은 `docs/team_requests.md`의 요청 ID 기준으로 확인하고, 확정 전이면 `local` 프로필 고정 구현으로 먼저 개발한다.
- 내부 API도 `ApiResponse` 형식을 쓰고, 내부 서비스의 에러 코드는 호출한 서비스에 그대로 전파한다. 그 외 오류는 502(`COMMON5020`).
- FeignClient 메서드는 `ApiResponse` 없이 `ResponseEntity<본문 타입>`으로 받는다. 본문을 쓰지 않으면 `ResponseEntity<Void>`다. 호출하는 내부 API(coupon-service 예약, shop-service 조회)가 본문을 `ApiResponse`로 감싸지 않고 내려준다. 단, user-service 배송지 내부 API는 `ApiResponse`로 감싸서 내려주므로 `ResponseEntity<ApiResponse<본문 타입>>`으로 받는다.
- 재고·쿠폰 예약·해제는 `orderUuid` 기준 멱등 요청으로 보낸다. 재시도해도 중복 차감되지 않아야 한다.

## Kafka · Outbox

- 설정: `application.yaml`의 `spring.kafka`
  - 접속 주소: `SPRING_KAFKA_BOOTSTRAP_SERVERS`
  - consumer group: `order-service`
  - key와 value 모두 String 직렬화
- 토픽: 발행 `order.events`(aggregateType `ORDER`, key `orderUuid`), 수신 `payment.events`. 이벤트별 토픽을 만들지 않는다.
- payload와 순서는 [order_event_contract.md](order_event_contract.md)를 따른다.
- 발행
  - 상태 변경과 같은 트랜잭션에서 `EventEnvelope.of(payload)`를 `EventJson.toJson`으로 바꿔 `order_outbox`에 저장한다. 서비스 코드에서 `KafkaTemplate`을 직접 호출하지 않는다.
  - 릴레이 스케줄러가 미발행 건을 저장 순서대로 보내고 발행 표시를 한다. 보내는 값은 저장된 JSON 그대로, key는 `aggregate_uuid`다.
- 수신
  - 수신 트랜잭션 처음에 `EventJson.readEventId`로 읽은 id를 `ProcessedEventRepository.markProcessed`(`INSERT IGNORE`)로 선점한다. `false`면 이미 처리했거나 다른 트랜잭션이 처리 중이므로 건너뛴다. 동시에 들어온 두 번째 처리는 첫 트랜잭션이 끝날 때까지 기다리고, 첫 처리가 롤백되면 두 번째가 처리한다.
  - Outbox 발행 실패와 보상 실패는 지수 백오프(10초부터 2배, 상한 10분)로 다시 시도하고, 10번 실패하면 `FAILED`/`GAVE_UP`으로 남겨 운영자가 확인한다.
  - `EventJson.readEventType`으로 분기하고 필요한 이벤트만 `fromJson`으로 연다. 모르는 eventType은 무시한다.
  - 상태 전이가 허용되지 않는 이벤트(이미 취소된 주문의 승인 등)는 로그를 남기고 처리 완료로 기록한다.
- Producer, Consumer, 릴레이는 `orderevent/infrastructure/messaging`에 둔다.

## 저장소 역할 (기본안)

| 저장소 | 용도 |
|---|---|
| MySQL (JPA) | 주문, 주문 상품, 적용 쿠폰, 보상 기록, Outbox, 처리한 이벤트 |
| Redis | 필요 시 대상 단위 락 등 휘발성 데이터 |

기본안이다. 이 표에 없는 데이터를 새로 저장하거나 용도를 바꿀 때는 개발자에게 확인한다.
