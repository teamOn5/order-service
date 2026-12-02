# Kafka 이벤트 및 Outbox

## 이벤트 원칙

주문 상태 변경과 발행할 이벤트는 같은 DB 트랜잭션에서 `order_outbox`에 기록합니다. 별도 publisher가 미발행 레코드를 Kafka에 보내고 성공 여부를 반영합니다. 발행은 at-least-once로 간주하며 소비자는 `processed_events`로 멱등 처리합니다. 메시지 키는 aggregate UUID로 순서를 보존합니다.

`common-event`가 배포되기 전까지 공통 JSON Envelope를 JSON 문자열(String)로 직렬화합니다. 공통 모듈 출시 후 명시된 호환성 마이그레이션을 수행합니다.

```json
{
  "eventId":"uuid",
  "eventType":"order.paid",
  "aggregateType":"ORDER",
  "aggregateId":"order-uuid",
  "occurredAt":"2026-12-02T12:00:00Z",
  "payload":{"orderUuid":"order-uuid","userUuid":"user-uuid","items":[]}
}
```

## 이벤트 목록

| Event type | 발행/수신 | 동작 |
|---|---|---|
| `order.created` | order-service 발행 | 알림/감사 전용. 재고/쿠폰 예약 트리거로 사용하지 않음 |
| `order.paid` | order-service 발행 | 결제 승인 후 주문 상태 이벤트; 다른 서비스가 소비 |
| `order.canceled` | order-service 발행 | 주문 취소와 예약 해제 후속 처리 |
| `auth.user.soft-deleted` | auth 발행, order-service 소비 | CREATED 미결제 주문을 멱등 취소하고 예약 해제 |

판매자 매출 통계 API는 이 서비스 범위가 아닙니다. `order.paid`, `order.canceled` 원천 이벤트만 발행합니다.

결제 실패(`/payments/fail`) 검증 시 결제 시도는 `FAILED`, 주문 및 항목은 즉시 `CANCELED`가 되며 `order.canceled` Outbox를 기록합니다. 15분 `READY` TTL 만료도 미승인 주문 취소 이벤트를 발행합니다. PG `UNKNOWN`은 `PROCESSING`/`UNKNOWN`으로 유지하고 PG reconciliation 전 예약 리소스를 해제하지 않습니다.

## 소비·멱등성·오류 처리

소비자는 처리 트랜잭션 안에서 `eventId`를 `processed_events`에 유일하게 등록하고 업무 변경을 적용합니다. 이미 등록된 이벤트는 성공으로 확인만 하고 부수효과를 반복하지 않습니다. 삭제 이벤트 처리도 주문 단위 멱등 키로 실행합니다.

재시도 가능한 일시 오류는 지수형 backoff와 상한을 적용합니다. 파싱 실패, 스키마 비호환, 재시도 한도 초과는 DLQ로 보냅니다. DLQ 레코드에는 원본 토픽/파티션/오프셋, eventId, 오류 요약, 최초 발생 시각을 보존하되 개인정보와 비밀을 로그에 복제하지 않습니다. 재처리는 권한 있는 운영 절차와 중복 방지 키를 거칩니다.

## 탈퇴 및 법정 기록

`auth.user.soft-deleted` 수신 시 미결제 `CREATED` 주문은 멱등 취소하고 재고/쿠폰 예약을 해제합니다. 활성 운영 주문 데이터에서는 불필요한 수령인/프로필 PII를 즉시 마스킹 또는 삭제합니다. 법정 거래기록과 최소 식별정보만 접근 제한된 별도 보관소에 범주별 법정기간 보존하고 만료 시 별도 사본을 삭제/비식별화합니다: 계약·청약철회 5년, 대금결제·재화공급 5년, 소비자 불만·분쟁처리 해당 시 3년. 필드별 범위와 범주별 기간은 구현 전 **법무 확인 필요**이며, 무관한 프로필 데이터는 보관하지 않습니다.
