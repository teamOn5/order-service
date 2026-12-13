# 공통 모듈 (`com.msa.common.*`)

GitHub Packages(`https://maven.pkg.github.com/teamon5/common-module`)에서 받는다.
사용 전에 실제 클래스와 메서드를 확인하고, 구현을 추측하지 않는다. 소스 jar 위치는 `~/.gradle/caches/modules-2/files-2.1/com.teamon5/`이다.
공통 모듈이 이미 제공하는 기능은 서비스 안에 다시 구현하지 않는다.
버전은 `build.gradle`에 선언된 값을 기준으로 하고, 올릴 때는 저장소 태그(`{모듈명}-v*`)를 확인한다.

## common-core (`com.msa.common.core`)

- `error`
  - `ErrorCode`: `status()`, `code()`, `message()`
  - `CommonErrorCode`: INVALID_INPUT, NOT_FOUND, CONFLICT, EXTERNAL_SERVICE_ERROR 등 공통 에러
  - `BusinessException(errorCode)`, `(errorCode, detail)`, `(errorCode, cause)`
  - `ErrorCodeValidator.validate(ErrorCode[])`: 코드 형식 `^[A-Z]+(\d{3})\d{0,2}$`, 상태 3자리 = `status()`
- `page`
  - `PageConstants`: `DEFAULT_PAGE=0`, `DEFAULT_SIZE=20`, `MAX_SIZE=100`
  - `PageResult<T>`: `of(content, page, size, totalElements)`, `map()`
  - `CursorResult<T>`: `of(content, nextCursor)`, `map()`
- `type`: `MediaType`, `ShopRole`, `UserRole`

## common-web (`com.msa.common.web`)

- `response`
  - `ApiResponse<T>`: `status`, `code`, `message`, `data`, `errors`, `timestamp`
  - `ApiResponses`: `ok(data)`, `ok()`, `created(data)`, `fail(errorCode)`. 반환형은 `ResponseEntity<ApiResponse<T>>`
  - `FieldErrorResponse`, `SuccessCode`(`COMMON2000`, `COMMON2010`)
- `exception.GlobalExceptionHandler`
  - 자동 설정(`CommonWebAutoConfiguration`)으로 등록된다.
  - `BusinessException`, 검증 예외, 타입 불일치, 404, 405, 그 밖의 `Exception`을 처리한다.
  - 같은 예외를 처리하는 `@RestControllerAdvice`를 서비스 안에 만들지 않는다.

## common-monitoring (`com.msa.common.monitoring`)

EnvironmentPostProcessor가 가장 낮은 우선순위로 아래 기본값을 넣는다. 이 설정들을 `application.yaml`에 다시 작성하지 않는다.

- `management.endpoints.web.exposure.include=health,info,prometheus`
- `management.metrics.tags.application=${spring.application.name}`
- `management.metrics.distribution.percentiles-histogram.http.server.requests=true`
- `eureka.instance.metadata-map[prometheus.scrape|prometheus.path]`
- `eureka.instance.prefer-ip-address=true`

## common-auth (`com.msa.common.auth`)

Gateway 헤더(`X-Account-Id`, `X-User-Role`, `X-Internal-Token`)로 현재 사용자·역할을 확인하고, 서비스 간 호출에 서명한다. 의존성만 추가하면 자동 설정된다.

- `InternalTokenFilter`: `X-Internal-Token` 서명 검증. `common.auth.internal-token.mode`(`OFF`/`LOG`/`ENFORCE`), 키 `INTERNAL_TOKEN_SECRET`(32바이트 이상)
- `AccessRuleFilter`: `common.auth.access-rules` 경로 규칙(`permit-all`, `authenticated`, `roles`), 요청 동안 `AuthContextHolder`에 사용자를 담는다.
- `AuthContextHolder`: `current()`, `require()`, `currentAccountId()`. Kafka 컨슈머·스케줄러 스레드에서는 비어 있다.
- `@CurrentUser AuthUser`, `@RequireRole`: 컨트롤러용. order는 Swagger 테스트를 위해 `@RequestHeader`를 유지한다.
- Feign 서명 인터셉터: `url` 없이 서비스 이름으로 부르는 클라이언트에 자동 등록된다. `url`을 지정한 내부 클라이언트는 `InternalFeignConfig`를 지정한다.

## common-event (`com.msa.common.event`)

Kafka 이벤트의 공통 Envelope와 String(JSON) 직렬화를 제공한다. Spring·spring-kafka에 의존하지 않으므로 Kafka 연동은 `StringSerializer`/`StringDeserializer`로 서비스에서 처리한다.

- `EventEnvelope<T extends EventPayload>`: `eventId`, `eventType`, `aggregateType`, `aggregateUuid`, `occurredAt`, `payload`
  - `EventEnvelope.of(payload)`, `of(payload, occurredAt)`: `eventId`를 만들고 나머지는 payload에서 채운다.
  - `kafkaKey()`: `aggregateUuid`
- `EventPayload`: `eventType()`, `aggregateType()`, `aggregateUuid()`
- `AggregateType`: `ORDER`, `PAYMENT` 등
- `EventTopics`: 도메인당 토픽 하나 (`live.events`, `coupon.events` …)
- `EventJson`
  - `toJson(envelope)`: Outbox 저장·Kafka 발행
  - `fromJson(json, XxxEvent.class)`: payload까지 역직렬화
  - `readEventId(json)`: 중복 확인용
  - `readEventType(json)`: 분기용
  - 실패 시 `BusinessException(EVENT_SERIALIZE_FAILED / EVENT_DESERIALIZE_FAILED)`

### order에서 쓰는 규칙

- 주문 이벤트는 common-event 1.4.0의 `com.msa.common.event.order` 클래스(`OrderCreatedEvent`, `OrderPaidEvent`, `OrderCancelRequestedEvent`, `OrderCanceledEvent`, `OrderDeliveryUpdatedEvent`, `OrderItemLine`, `AppliedCoupon`)와 `OrderEventType`, `EventTopics.ORDER_EVENTS`를 쓴다. order-service 안에 주문 이벤트 클래스를 따로 만들지 않는다.
- 결제 이벤트(`PaymentApprovedEvent`, `PaymentFailedEvent`)와 `payment.events` 토픽은 아직 common-event에 없어 `orderevent/application/dto`의 로컬 record를 쓴다. 결제 구현 때 common-event에 추가하고 바꾼다.
- payload 작성 규칙: record, 식별자는 UUID만, 금액은 `long`, 클래스명 `{과거형}Event`, eventType은 `Event`를 뺀 이름, 늘어날 수 있는 상태 값은 String.
- 필드 추가는 하위 호환이다. 삭제·이름·타입 변경은 팀에 먼저 공유하고 받는 쪽이 모두 새 버전으로 올린 뒤 바꾼다.
- 발행·수신 흐름은 [convention.md](convention.md#kafka--outbox)를 따른다.
- common-event에 없는 이벤트 클래스는 임의로 만들지 않는다. 필요하면 개발자에게 먼저 확인한다.
