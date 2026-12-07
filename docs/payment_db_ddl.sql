-- =====================================================================
-- payment 모듈 DDL v1 — payment 모듈 전용 (order_db, MySQL 8.0)
-- 확정: #103 (참고안 payment_db_ddl_reference.sql 승격)
-- 문서: docs/payment_api_spec.md (API), docs/payment_event_contract.md (이벤트)
--   * order 테이블과 FK·JOIN 없이 order_uuid(CHAR(36))로만 참조한다. 같은 DB에 있어도 order 코드는 이 테이블을 읽지 않는다.
--   * 주문 1건 = 결제 1건 (payments.order_uuid 유니크). OrderCreated 중복 수신도 이 키로 막는다.
--   * 토스 orderId = payments.payment_uuid (별도 PG 주문번호 컬럼 없음)
--   * READY 15분 만료 판단은 payment가 한다. expires_at = OrderCreated.orderedAt + 15분.
--     PROCESSING 결제와 UNKNOWN 거래는 만료시키지 않는다.
--   * PG UNKNOWN은 결제 상태가 아니라 거래(payment_transactions) 상태다. 결제는 PROCESSING에 머문다.
--   * 회원 식별자는 account_uuid CHAR(36) (= X-Account-Id, 결제위젯 customerKey)
-- =====================================================================

-- 1. 결제 — 주문 1건당 1행
CREATE TABLE payments (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    payment_uuid          CHAR(36)     NOT NULL COMMENT '외부 노출 결제 ID. 토스 orderId로도 쓴다',
    order_uuid            CHAR(36)     NOT NULL COMMENT 'OrderCreated로 받은 주문 UUID',
    account_uuid          CHAR(36)     NOT NULL COMMENT '주문자. 본인 결제 확인, 결제위젯 customerKey',
    order_name            VARCHAR(100) NOT NULL COMMENT '결제위젯 표시용 주문명 (OrderCreated.orderName)',
    payment_key           VARCHAR(200) NULL     COMMENT '토스 paymentKey. 승인 요청 시 채워짐',
    amount                BIGINT       NOT NULL COMMENT '결제 요청 금액 (OrderCreated.finalPaymentAmount)',
    canceled_amount       BIGINT       NOT NULL DEFAULT 0 COMMENT '누적 취소(환불) 금액',
    status                VARCHAR(30)  NOT NULL DEFAULT 'READY' COMMENT 'READY | PROCESSING | APPROVED | FAILED | EXPIRED | PARTIALLY_CANCELED | CANCELED',
    method                VARCHAR(50)  NULL     COMMENT '토스 결제수단 (카드, 간편결제 등)',
    receipt_url           VARCHAR(2048) NULL    COMMENT '토스 영수증 URL',
    fail_code             VARCHAR(100) NULL     COMMENT 'FAILED일 때 원인 코드',
    fail_message          VARCHAR(510) NULL,
    expires_at            DATETIME(6)  NOT NULL COMMENT 'READY 만료 시각 (orderedAt + 15분)',
    approved_at           DATETIME(6)  NULL,
    canceled_at           DATETIME(6)  NULL     COMMENT '마지막 취소 시각 (READY 취소·만료·환불)',
    version               BIGINT       NOT NULL DEFAULT 0 COMMENT '낙관적 락',
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_payments_uuid (payment_uuid),
    UNIQUE KEY uk_payments_order (order_uuid) COMMENT '주문 1건 = 결제 1건 (OrderCreated 중복 수신 방어)',
    UNIQUE KEY uk_payments_payment_key (payment_key),
    KEY idx_payments_expire (status, expires_at) COMMENT 'READY 만료 스케줄러',
    CONSTRAINT ck_payments_amount CHECK (amount >= 0 AND canceled_amount BETWEEN 0 AND amount)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='결제';

-- 2. 결제 거래 이력 — PG 승인·취소 호출 1회당 1행
CREATE TABLE payment_transactions (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    transaction_uuid      CHAR(36)     NOT NULL,
    payment_id            BIGINT       NOT NULL,
    parent_transaction_id BIGINT       NULL     COMMENT '취소 거래가 가리키는 원 승인 거래',
    transaction_type      VARCHAR(20)  NOT NULL COMMENT 'APPROVE | CANCEL',
    requested_amount      BIGINT       NOT NULL,
    status                VARCHAR(20)  NOT NULL COMMENT 'PROCESSING | UNKNOWN | SUCCEEDED | FAILED',
    idempotency_key       VARCHAR(300) NOT NULL COMMENT '토스 Idempotency-Key 헤더 값 (승인 = transaction_uuid, 취소 = cancel_request_uuid)',
    pg_transaction_key    VARCHAR(64)  NULL     COMMENT '토스 transactionKey',
    cancel_request_uuid   CHAR(36)     NULL     COMMENT 'CANCEL 거래의 원 취소 요청 (OrderCancelRequested.cancelRequestUuid)',
    order_item_uuids      JSON         NULL     COMMENT 'CANCEL 거래의 취소 대상. 결과 이벤트에 그대로 돌려준다',
    cancel_reason         VARCHAR(255) NULL     COMMENT '토스 cancelReason',
    http_status           INT          NULL,
    fail_code             VARCHAR(100) NULL,
    fail_message          VARCHAR(510) NULL,
    succeeded_at          DATETIME(6)  NULL,
    reconcile_count       INT          NOT NULL DEFAULT 0 COMMENT '보정에서 토스 조회로 결과를 확인한 횟수 (최대 10)',
    next_reconcile_at     DATETIME(6)  NULL     COMMENT '다음 보정 확인 시각. NULL이면 바로 대상',
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_payment_tx_uuid (transaction_uuid),
    UNIQUE KEY uk_payment_tx_idempotency (payment_id, idempotency_key),
    UNIQUE KEY uk_payment_tx_cancel_request (cancel_request_uuid) COMMENT '같은 취소 요청으로 환불을 두 번 하지 않음',
    KEY idx_payment_tx_unknown (status, created_at) COMMENT 'UNKNOWN 보정 대상 조회',
    CONSTRAINT fk_payment_tx_payment FOREIGN KEY (payment_id) REFERENCES payments (id),
    CONSTRAINT fk_payment_tx_parent FOREIGN KEY (parent_transaction_id) REFERENCES payment_transactions (id),
    CONSTRAINT ck_payment_tx_amount CHECK (requested_amount > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='결제 거래 이력';

-- 3. payment 모듈 Outbox — payment.events 토픽
CREATE TABLE payment_outbox (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    event_id              CHAR(36)     NOT NULL,
    event_type            VARCHAR(50)  NOT NULL COMMENT 'PaymentApproved | PaymentFailed | PaymentCanceled | PaymentCancelFailed',
    aggregate_type        VARCHAR(30)  NOT NULL COMMENT 'PAYMENT',
    aggregate_uuid        CHAR(36)     NOT NULL COMMENT 'payment_uuid (Kafka key). 주문 1건 = 결제 1건이라 주문 단위 순서도 보장',
    topic                 VARCHAR(100) NOT NULL,
    payload               JSON         NOT NULL,
    status                VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING | PUBLISHED | FAILED',
    retry_count           INT          NOT NULL DEFAULT 0,
    next_retry_at         DATETIME(6)  NULL,
    last_error            VARCHAR(1000) NULL,
    occurred_at           DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    published_at          DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_payment_outbox_event (event_id),
    KEY idx_payment_outbox_relay (status, next_retry_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='payment 모듈 Outbox';

-- 4. payment 모듈 수신 이벤트 멱등 처리 — order.events의 OrderCreated, OrderCancelRequested
CREATE TABLE payment_processed_events (
    event_id              CHAR(36)     NOT NULL,
    event_type            VARCHAR(50)  NOT NULL,
    processed_at          DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='payment 모듈 수신 이벤트 멱등 로그';

-- 5. 승인 중(PROCESSING)에 받은 주문 취소 요청 — 승인이 끝나면 스케줄러가 이어서 처리한다 (P-12)
CREATE TABLE payment_pending_cancels (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    payment_id            BIGINT       NOT NULL,
    cancel_request_uuid   CHAR(36)     NOT NULL COMMENT 'OrderCancelRequested.cancelRequestUuid',
    cancel_type           VARCHAR(20)  NOT NULL COMMENT 'FULL | PARTIAL',
    order_item_uuids      JSON         NOT NULL COMMENT '결과 이벤트에 그대로 돌려준다',
    refund_amount         BIGINT       NOT NULL COMMENT 'order가 계산한 환불 요청 금액 (기록용)',
    reason                VARCHAR(50)  NULL     COMMENT 'OrderCancelRequested.reason (토스 cancelReason 문구 선택)',
    status                VARCHAR(20)  NOT NULL COMMENT 'WAITING | DONE',
    processed_at          DATETIME(6)  NULL,
    version               BIGINT       NOT NULL DEFAULT 0,
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_payment_pending_cancel_request (cancel_request_uuid) COMMENT '같은 취소 요청을 두 번 저장하지 않음',
    KEY idx_payment_pending_cancel_status (status, id) COMMENT '대기 요청 처리 스케줄러',
    CONSTRAINT fk_payment_pending_cancel_payment FOREIGN KEY (payment_id) REFERENCES payments (id),
    CONSTRAINT ck_payment_pending_cancel_amount CHECK (refund_amount >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='승인 중 받은 취소 요청';
