-- =====================================================================
-- [참고용] payment 모듈 테이블 제안 — order 담당자가 생성하지 않음
-- 소유: payment 담당 개발자. 이 파일은 order 모듈과의 연동 계약을 맞추기 위한 참고안이며,
--       실제 스키마·컬럼·제약은 payment 담당자가 결정한다.
--
-- order 모듈이 payment 쪽에 기대하는 계약 (이것만 지켜지면 나머지는 자유)
--   1. order 테이블과 FK·JOIN 없이 order_uuid(CHAR(36))로만 참조
--   2. order.created 에 orderUuid·accountUuid·결제금액을 담아 보냄. 이를 받아 READY를 만드는 시점과
--      /payments/ready 의 이벤트 미도착 처리 방식은 payment 담당 결정 (같은 주문 중복 수신은 멱등 처리 권장)
--   3. READY 15분 만료(TTL) 판단은 payment 모듈이 소유 → 만료 시 payment.canceled(reason=EXPIRED) 발행
--      PROCESSING / UNKNOWN 상태는 만료시키지 않음. order 는 만료 타이머를 두지 않음
--   4. OrderCancelRequested(전체 또는 orderItem 목록, cancelRequestUuid) 수신 시
--      결제 전이면 READY 취소, 결제 후면 PG 환불 → 성공: PaymentCanceled / 실패: PaymentCancelFailed
--      (결과 이벤트에 cancelRequestUuid 를 그대로 돌려줌)
--   5. PaymentApproved / PaymentFailed / PaymentCanceled / PaymentCancelFailed 를 Outbox → Kafka 토픽 payment.events 로 발행
--      (common-event 규격: aggregateType=PAYMENT, aggregateUuid=Kafka key=paymentUuid, payload 에 orderUuid 필수)
--      상세 필드: docs/order_event_contract.md 3-1
--   6. PG UNKNOWN 은 어떤 이벤트도 발행하지 않고 보정 대상으로 남김 (보정 주체·주기는 payment 담당 결정)
--   7. 회원 식별자는 account_uuid CHAR(36) (= X-Account-Id)
-- =====================================================================

-- ---------------------------------------------------------------------
-- [payment 모듈] order 테이블과 FK 없음, order_uuid로만 참조
-- ---------------------------------------------------------------------

-- 8. 결제 (구 Untitled3)
CREATE TABLE payments (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    payment_uuid          CHAR(36)     NOT NULL,
    order_uuid            CHAR(36)     NOT NULL COMMENT 'order.created 이벤트로 받은 주문 UUID',
    account_uuid          CHAR(36)     NOT NULL COMMENT '본인 결제 검증용 스냅샷',
    pg_order_id           VARCHAR(64)  NOT NULL COMMENT '토스 orderId',
    payment_key           VARCHAR(200) NULL     COMMENT '토스 paymentKey, 승인 후 채워짐',
    amount                BIGINT       NOT NULL COMMENT '결제 요청 금액 (order.created 의 finalPaymentAmount)',
    canceled_amount       BIGINT       NOT NULL DEFAULT 0 COMMENT '누적 취소(환불) 금액',
    status                VARCHAR(30)  NOT NULL DEFAULT 'READY' COMMENT 'READY | PROCESSING | APPROVED | FAILED | EXPIRED | PARTIALLY_CANCELED | CANCELED',
    method                VARCHAR(50)  NULL     COMMENT '결제수단',
    receipt_url           VARCHAR(2048) NULL    COMMENT '토스 영수증',
    expires_at            DATETIME(6)  NOT NULL COMMENT 'READY 만료 시각 (생성 + 15분), TTL 소유자는 payment',
    approved_at           DATETIME(6)  NULL,
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_payments_uuid (payment_uuid),
    UNIQUE KEY uk_payments_order (order_uuid) COMMENT '주문 1건 = 결제 1건 (order.created 중복 수신 방어)',
    UNIQUE KEY uk_payments_pg_order (pg_order_id),
    UNIQUE KEY uk_payments_payment_key (payment_key),
    KEY idx_payments_expire (status, expires_at) COMMENT 'READY 만료 스케줄러',
    CONSTRAINT ck_payments_amount CHECK (amount >= 0 AND canceled_amount BETWEEN 0 AND amount)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='결제';

-- 9. 결제 거래 이력 (구 Untitled4) — 승인·취소 1회당 1행
CREATE TABLE payment_transactions (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    transaction_uuid      CHAR(36)     NOT NULL,
    payment_id            BIGINT       NOT NULL,
    parent_transaction_id BIGINT       NULL     COMMENT '취소 거래가 가리키는 원 승인 거래',
    transaction_type      VARCHAR(20)  NOT NULL COMMENT 'APPROVE | CANCEL',
    requested_amount      BIGINT       NOT NULL,
    status                VARCHAR(20)  NOT NULL COMMENT 'PROCESSING | UNKNOWN | SUCCEEDED | FAILED',
    idempotency_key       VARCHAR(300) NOT NULL,
    pg_transaction_key    VARCHAR(64)  NULL     COMMENT '토스 transactionKey',
    cancel_reason         VARCHAR(255) NULL,
    http_status           INT          NULL,
    fail_code             VARCHAR(100) NULL,
    fail_message          VARCHAR(510) NULL,
    succeeded_at          DATETIME(6)  NULL,
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_payment_tx_uuid (transaction_uuid),
    UNIQUE KEY uk_payment_tx_idempotency (payment_id, idempotency_key),
    KEY idx_payment_tx_unknown (status, created_at) COMMENT 'UNKNOWN 보정 대상 조회',
    CONSTRAINT fk_payment_tx_payment FOREIGN KEY (payment_id) REFERENCES payments (id),
    CONSTRAINT fk_payment_tx_parent FOREIGN KEY (parent_transaction_id) REFERENCES payment_transactions (id),
    CONSTRAINT ck_payment_tx_amount CHECK (requested_amount > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='결제 거래 이력';

-- 10. payment 모듈 Outbox (payment.approved / payment.failed / payment.canceled / payment.cancel-failed)
CREATE TABLE payment_outbox (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    event_id              CHAR(36)     NOT NULL,
    event_type            VARCHAR(50)  NOT NULL,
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

-- 11. payment 모듈 수신 이벤트 멱등 처리 (order.created, order.cancel-requested)
CREATE TABLE payment_processed_events (
    event_id              CHAR(36)     NOT NULL,
    event_type            VARCHAR(50)  NOT NULL,
    processed_at          DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='payment 모듈 수신 이벤트 멱등 로그';
