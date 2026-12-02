# DB 스키마 및 MySQL 8.0 DDL

> **Draft pending access** — Issue #2 API 명세 Notion 페이지(`14079de828af829b9c3f81ecaf5a1c37`)가 404이며 ERDCloud(`sfarAe2SEvbNkgNJn`) 스키마를 자동 추출할 수 없었습니다. 아래 `orders`, `order_items`, `order_deliveries`를 포함한 전체 DDL은 기능명세 시트와 PR #3을 작업 기준으로 작성한 초안입니다. 원본 명세/ERD 접근 및 도메인 오너 검토 전 확정 스키마로 사용하지 마세요.

엔진은 MySQL 8.0/InnoDB, 시간은 UTC 기준입니다. UUID는 `CHAR(36)`로 표기한 작업 초안이며 저장 방식/길이와 정밀도는 ERD 확인 후 조정합니다. 결제 식별자 및 주소 필드는 실제 계약 검토가 필요합니다.

배송비 규칙: shop 단위 묶음 배송비는 그 shop의 첫 `order_items` 행에만 기록하고 같은 shop의 나머지 행은 0으로 둡니다. 서비스 검증으로 `orders.total_delivery_fee = SUM(order_items.delivery_fee)`를 보장합니다.

```sql
CREATE DATABASE IF NOT EXISTS order_db
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE order_db;

-- 주문 헤더와 생성 시점 배송지 스냅샷
CREATE TABLE orders (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_uuid CHAR(36) NOT NULL,
  user_uuid CHAR(36) NOT NULL,
  order_status VARCHAR(30) NOT NULL COMMENT 'CREATED, PAID, CANCEL_REQUESTED, RETURN_REQUESTED, CANCELED, CLOSED',
  purchase_type VARCHAR(20) NOT NULL COMMENT 'CART 또는 DIRECT',
  total_item_amount BIGINT NOT NULL,
  total_discount_amount BIGINT NOT NULL DEFAULT 0,
  total_delivery_fee BIGINT NOT NULL DEFAULT 0,
  total_amount BIGINT NOT NULL,
  receiver_name VARCHAR(100) NOT NULL,
  receiver_phone VARCHAR(30) NOT NULL,
  shipping_postal_code VARCHAR(20) NOT NULL,
  shipping_address1 VARCHAR(255) NOT NULL,
  shipping_address2 VARCHAR(255) NULL,
  shipping_memo VARCHAR(500) NULL,
  payment_deadline DATETIME(6) NOT NULL,
  paid_at DATETIME(6) NULL,
  canceled_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id), UNIQUE KEY uk_orders_uuid (order_uuid),
  KEY ix_orders_user_created (user_uuid, created_at),
  KEY ix_orders_status_deadline (order_status, payment_deadline)
) ENGINE=InnoDB COMMENT='주문 및 불변 배송지 스냅샷';

-- 주문 시점의 상품/가격 및 shop별 배송비 배분
CREATE TABLE order_items (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_item_uuid CHAR(36) NOT NULL,
  order_id BIGINT NOT NULL,
  shop_uuid CHAR(36) NOT NULL,
  product_uuid CHAR(36) NOT NULL,
  product_name VARCHAR(255) NOT NULL,
  option_snapshot JSON NULL,
  quantity INT NOT NULL,
  unit_price BIGINT NOT NULL,
  item_amount BIGINT NOT NULL,
  discount_amount BIGINT NOT NULL DEFAULT 0,
  delivery_fee BIGINT NOT NULL DEFAULT 0 COMMENT 'shop bundle fee는 shop당 첫 항목에만, 나머지 0',
  item_status VARCHAR(30) NOT NULL COMMENT 'ORDERED, CANCEL_REQUESTED, RETURN_REQUESTED, CANCELED, RETURNED',
  source_type VARCHAR(20) NOT NULL COMMENT 'CART 또는 DIRECT',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id), UNIQUE KEY uk_order_items_uuid (order_item_uuid),
  KEY ix_order_items_order (order_id), KEY ix_order_items_shop_status (shop_uuid, item_status),
  CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders(id),
  CONSTRAINT ck_order_items_quantity CHECK (quantity > 0)
) ENGINE=InnoDB COMMENT='주문 항목 스냅샷';

-- 판매자 배송 지시/송장 정보
CREATE TABLE order_deliveries (
  id BIGINT NOT NULL AUTO_INCREMENT,
  delivery_uuid CHAR(36) NOT NULL,
  order_id BIGINT NOT NULL,
  shop_uuid CHAR(36) NOT NULL,
  delivery_status VARCHAR(30) NOT NULL COMMENT 'PREPARING, IN_DELIVERY, DELIVERED, RETURNING, RETURNED',
  carrier_code VARCHAR(50) NULL,
  tracking_number VARCHAR(100) NULL,
  shipped_at DATETIME(6) NULL,
  delivered_at DATETIME(6) NULL,
  return_confirmed_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id), UNIQUE KEY uk_order_deliveries_uuid (delivery_uuid),
  KEY ix_order_deliveries_order_shop (order_id, shop_uuid),
  CONSTRAINT fk_order_deliveries_order FOREIGN KEY (order_id) REFERENCES orders(id)
) ENGINE=InnoDB COMMENT='판매자별 배송 추적';

-- 결제 집계/현재 결제 상태
CREATE TABLE payments (
  id BIGINT NOT NULL AUTO_INCREMENT,
  payment_uuid CHAR(36) NOT NULL,
  order_id BIGINT NOT NULL,
  payment_status VARCHAR(30) NOT NULL COMMENT 'READY, PROCESSING, PAID, FAILED, PARTIALLY_REFUNDED, REFUNDED',
  payment_method VARCHAR(40) NULL,
  pg_provider VARCHAR(40) NOT NULL DEFAULT 'TOSS_PAYMENTS',
  amount BIGINT NOT NULL,
  approved_at DATETIME(6) NULL,
  failed_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id), UNIQUE KEY uk_payments_uuid (payment_uuid),
  KEY ix_payments_order (order_id), KEY ix_payments_status (payment_status),
  CONSTRAINT fk_payments_order FOREIGN KEY (order_id) REFERENCES orders(id)
) ENGINE=InnoDB COMMENT='주문 결제 상태';

-- PG 요청/응답 이력 및 부분 취소 거래
CREATE TABLE payment_transactions (
  id BIGINT NOT NULL AUTO_INCREMENT,
  transaction_uuid CHAR(36) NOT NULL,
  payment_id BIGINT NOT NULL,
  transaction_type VARCHAR(30) NOT NULL COMMENT 'APPROVE, FAIL, CANCEL, PARTIAL_CANCEL, REFUND',
  transaction_status VARCHAR(30) NOT NULL COMMENT 'READY, PROCESSING, UNKNOWN, APPROVED, FAILED, CANCELED',
  order_item_uuid CHAR(36) NULL COMMENT '항목 단위 부분 취소/환불 시 지정',
  pg_transaction_key VARCHAR(200) NULL,
  idempotency_key VARCHAR(200) NOT NULL,
  amount BIGINT NOT NULL,
  failure_code VARCHAR(100) NULL,
  requested_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  completed_at DATETIME(6) NULL,
  PRIMARY KEY (id), UNIQUE KEY uk_payment_tx_uuid (transaction_uuid),
  UNIQUE KEY uk_payment_tx_idempotency (idempotency_key),
  KEY ix_payment_tx_payment (payment_id), KEY ix_payment_tx_pg_key (pg_transaction_key),
  CONSTRAINT fk_payment_tx_payment FOREIGN KEY (payment_id) REFERENCES payments(id)
) ENGINE=InnoDB COMMENT='PG 거래 시도/취소 이력';

-- 비동기 이벤트의 원자적 저장
CREATE TABLE order_outbox (
  id BIGINT NOT NULL AUTO_INCREMENT,
  event_id CHAR(36) NOT NULL,
  event_type VARCHAR(150) NOT NULL,
  aggregate_type VARCHAR(80) NOT NULL,
  aggregate_id CHAR(36) NOT NULL,
  payload JSON NOT NULL,
  occurred_at DATETIME(6) NOT NULL,
  published_at DATETIME(6) NULL,
  publish_attempts INT NOT NULL DEFAULT 0,
  last_error VARCHAR(1000) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id), UNIQUE KEY uk_order_outbox_event (event_id),
  KEY ix_order_outbox_pending (published_at, created_at), KEY ix_order_outbox_aggregate (aggregate_type, aggregate_id)
) ENGINE=InnoDB COMMENT='Transactional Outbox';

-- 소비 이벤트 중복 방지
CREATE TABLE processed_events (
  id BIGINT NOT NULL AUTO_INCREMENT,
  consumer_name VARCHAR(150) NOT NULL,
  event_id CHAR(36) NOT NULL,
  event_type VARCHAR(150) NOT NULL,
  processed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id), UNIQUE KEY uk_processed_consumer_event (consumer_name, event_id),
  KEY ix_processed_events_time (processed_at)
) ENGINE=InnoDB COMMENT='Consumer idempotency ledger';
```

탈퇴 이벤트 시 활성 운영 주문 표의 불필요한 수령인/프로필 PII를 즉시 마스킹/삭제합니다. 법정 거래기록과 최소 식별정보는 별도 접근 제한 저장소에서 범주별 보존하며 만료 시 분리 사본도 삭제/비식별화합니다: 계약·청약철회 5년, 대금결제·재화공급 5년, 소비자 불만·분쟁처리 해당 시 3년. 분리 저장소의 스키마와 접근통제, 필드별 범위 및 범주별 기간은 구현 전 **법무 확인 필요**입니다. 위 7개 운영 표가 법적 보존 결정을 대신하지 않습니다.
