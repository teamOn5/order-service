-- order_db 전체 스키마 (docs/order_db_ddl.sql + docs/payment_db_ddl.sql, #218 시점).
-- 이미 테이블이 있는 기존 DB에서도 돌 수 있게 CREATE TABLE IF NOT EXISTS 로 만든다.
-- 이후 스키마 변경은 이 파일을 고치지 않고 docs 수정 + 새 버전(V3~)으로 추가한다.

-- =====================================================================
-- order-service DDL 수정안 v3 — order 모듈 전용 (order_db, MySQL 8.0)
-- ※ 결제 테이블(payments 등)은 payment 모듈 소유라 이 파일에 포함하지 않는다.
--   결제 테이블: docs/payment_db_ddl.sql
-- 기준: 팀 ERD(주문 → 쇼핑몰별주문 → 주문상품 3단 구조) + AGENTS.md 확정 사항 + 타 서비스 ERD 대조 결과
--   * order / payment 모듈은 서로 FK·JOIN 없이 UUID로만 참조하고, Outbox + Kafka 이벤트로만 통신
--   * 재고·쿠폰은 reserve → confirm → release
--   * 15분 결제 대기 만료(TTL)는 payment 모듈이 소유. order는 만료 타이머를 두지 않음
--   * 취소·만료 확정은 payment 이벤트 수신 후에만 (order.cancel-requested → payment.canceled → order.canceled)
--   * 쿠폰은 coupon-service 단일 담당
--   * 이벤트 규격은 common-event EventEnvelope(eventId, eventType, aggregateUuid, occurredAt, payload)
--   * 서비스 간 참조는 UUID CHAR(36)만 사용. 회원 = auth-service account_uuid (= JWT sub = X-Account-Id)
--   * 금액은 모두 원 단위 BIGINT, 시각은 DATETIME(6)
--
-- 원 ERD 대비 제외: 주문TTL(→ payments.expires_at), 주문상태(→ orders.status 통합),
--                   주문미디어(→ order_items.purchase_channel / source_content_uuid, 상품 단위 구매 경로)
-- 보류: 탈퇴 회원 법정 보존 분리 저장소(범주별 필드·기간 법무 확인 후)
--
-- [타 서비스 확정 대기 — 확정되면 표시된 컬럼만 조정]
--   (P1) product: 옵션 없는 상품도 기본 옵션조합이 생기는지   → order_items.option_combination_uuid NULL 여부
--   (P2) 배송비 정책 소유 서비스·구조 미정                     → order_shops.delivery_policy_snapshot (JSON)
--   (U1) 회원 실명 제공 여부                                    → orders.orderer_name NULL 허용
-- =====================================================================

-- ---------------------------------------------------------------------
-- [order 모듈]
-- ---------------------------------------------------------------------

-- 1. 주문 (구 `주문` + `주문상태`)
CREATE TABLE IF NOT EXISTS orders (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    order_uuid            CHAR(36)     NOT NULL COMMENT '외부·서비스 간 식별자 (구 주문번호 UUID)',
    order_number          VARCHAR(30)  NOT NULL COMMENT '고객·CS 노출용 (예: ORD20261203000001)',
    account_uuid          CHAR(36)     NOT NULL COMMENT '주문자 = X-Account-Id (auth-service account_uuid)',
    idempotency_key       VARCHAR(100) NOT NULL COMMENT 'Idempotency-Key 헤더, 중복 주문 방지',
    order_source          VARCHAR(20)  NOT NULL COMMENT 'CART | DIRECT (구매 경로는 상품 단위로 order_items.purchase_channel 에 기록)',
    status                VARCHAR(30)  NOT NULL COMMENT 'CREATED | PAID | CANCEL_REQUESTED | PARTIALLY_CANCELED | CANCELED | COMPLETED',
    status_before_cancel  VARCHAR(30)  NULL     COMMENT 'CANCEL_REQUESTED 직전 상태. PaymentCancelFailed 수신 시 이 값으로 복귀',
    cancel_request_uuid   CHAR(36)     NULL     COMMENT '처리 중인 취소 요청 키 (OrderCancelRequested.cancelRequestUuid). 결과 이벤트와 대조, 완료 시 NULL',
    cancel_reason         VARCHAR(30)  NULL     COMMENT '처리 중인 취소 요청 사유 BUYER_REQUEST | SELLER_REQUEST | COUPON_RESERVATION_RELEASED | INVENTORY_RESERVATION_RELEASED | USER_WITHDRAWN | SELLER_APPROVED_RETURN. OrderCanceled.reason으로 보냄, 완료 시 NULL',

    -- 금액 (불변식: final_payment_amount = total_product_amount - total_discount_amount + total_delivery_fee)
    total_regular_amount  BIGINT       NOT NULL COMMENT '정상가 합계 (구 전체금액, 화면 표시용)',
    total_product_amount  BIGINT       NOT NULL COMMENT '판매가 합계 = SUM(order_shops.product_amount)',
    total_discount_amount BIGINT       NOT NULL DEFAULT 0 COMMENT '쿠폰 할인 합계 = SUM(order_coupons.discount_amount)',
    total_delivery_fee    BIGINT       NOT NULL DEFAULT 0 COMMENT '= SUM(order_shops.delivery_fee)',
    final_payment_amount  BIGINT       NOT NULL COMMENT '결제 요청 금액 (구 주문금액)',
    total_refunded_amount BIGINT       NOT NULL DEFAULT 0 COMMENT '누적 환불액 (부분 취소 반영)',

    -- 주문자·배송지 스냅샷 (주문 1건 = 배송지 1곳, 탈퇴 시 마스킹 대상)
    orderer_name          VARCHAR(50)  NULL     COMMENT '(U1) user-service 실명 제공 확정 전까지 NULL 허용',
    receiver_name         VARCHAR(50)  NOT NULL,
    receiver_phone        VARCHAR(20)  NOT NULL,
    zip_code              VARCHAR(10)  NOT NULL,
    address               VARCHAR(255) NOT NULL,
    address_detail        VARCHAR(255) NULL,
    address_alias         VARCHAR(20)  NULL     COMMENT 'user-service 배송지 별칭 스냅샷',
    source_address_uuid   CHAR(36)     NULL     COMMENT '저장 배송지에서 가져온 경우 user_delivery_addresses.public_id',
    personal_info_masked_at DATETIME(6) NULL    COMMENT '탈퇴(auth.events AccountWithdrawn) 후 개인정보 마스킹 시각',

    ordered_at            DATETIME(6)  NOT NULL,
    paid_at               DATETIME(6)  NULL,
    canceled_at           DATETIME(6)  NULL,
    completed_at          DATETIME(6)  NULL,
    version               BIGINT       NOT NULL DEFAULT 0 COMMENT '낙관적 락. 결제 이벤트 처리와 취소 요청의 동시 상태 변경 방지',
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_orders_uuid (order_uuid),
    UNIQUE KEY uk_orders_number (order_number),
    UNIQUE KEY uk_orders_account_idempotency (account_uuid, idempotency_key),
    KEY idx_orders_account_ordered (account_uuid, ordered_at DESC, id DESC) COMMENT '회원 주문목록 커서 조회',
    KEY idx_orders_status_ordered (status, ordered_at) COMMENT '탈퇴 회원 CREATED 주문 정리 등',
    CONSTRAINT ck_orders_amount CHECK (final_payment_amount = total_product_amount - total_discount_amount + total_delivery_fee),
    CONSTRAINT ck_orders_amount_range CHECK (total_product_amount >= 0 AND total_discount_amount >= 0
        AND total_delivery_fee >= 0 AND final_payment_amount >= 0
        AND total_refunded_amount BETWEEN 0 AND final_payment_amount)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='주문';

-- 2. 쇼핑몰별 주문 (구 `쇼핑몰별주문내역`) = 묶음배송·판매자 처리 단위
CREATE TABLE IF NOT EXISTS order_shops (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    order_shop_uuid       CHAR(36)     NOT NULL,
    order_id              BIGINT       NOT NULL,
    shop_uuid             CHAR(36)     NOT NULL COMMENT '구 쇼핑몰아이디 (NULL → NOT NULL)',
    shop_name             VARCHAR(100) NOT NULL COMMENT '스냅샷',
    shop_image_url        VARCHAR(1000) NULL    COMMENT '스냅샷 URL (구 쇼핑몰이미지 LONG 미디어ID)',

    regular_amount        BIGINT       NOT NULL COMMENT '정상가 합계 (구 전체금액)',
    product_amount        BIGINT       NOT NULL COMMENT '판매가 합계 = SUM(order_items.line_amount)',
    discount_amount       BIGINT       NOT NULL DEFAULT 0 COMMENT '= SUM(order_items.coupon_discount_amount)',
    delivery_fee          BIGINT       NOT NULL DEFAULT 0 COMMENT '쇼핑몰 묶음배송비 (서버 계산)',
    payment_amount        BIGINT       NOT NULL COMMENT '구 총주문금액 = product_amount - discount_amount + delivery_fee',
    delivery_policy_snapshot JSON      NULL     COMMENT '(P2) 계산 근거 배송비 정책 스냅샷 (기본비·무료기준 등), 원천 확정 전 구조 유연하게',
    delivery_request      VARCHAR(255) NULL     COMMENT '배송 요청사항',

    -- 배송 (원 ERD에 없음, 판매자 배송 API용)
    delivery_status       VARCHAR(30)  NOT NULL COMMENT 'BEFORE_PAYMENT | READY_FOR_SHIPPING | IN_DELIVERY | DELIVERED | RETURN_REQUESTED | RETURNED | CANCELED',
    courier_company       VARCHAR(50)  NULL,
    tracking_number       VARCHAR(100) NULL,
    shipped_at            DATETIME(6)  NULL,
    delivered_at          DATETIME(6)  NULL,

    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_shops_uuid (order_shop_uuid),
    UNIQUE KEY uk_order_shops_order_shop (order_id, shop_uuid),
    KEY idx_order_shops_shop_created (shop_uuid, created_at DESC) COMMENT '판매자 주문목록',
    KEY idx_order_shops_shop_delivery (shop_uuid, delivery_status) COMMENT '판매자 배송목록 필터',
    CONSTRAINT fk_order_shops_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT ck_order_shops_amount CHECK (payment_amount = product_amount - discount_amount + delivery_fee)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='쇼핑몰별 주문 (묶음배송 단위)';

-- 3. 주문 상품 (부분 취소·환불 단위)
CREATE TABLE IF NOT EXISTS order_items (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    order_item_uuid       CHAR(36)     NOT NULL,
    order_shop_id         BIGINT       NOT NULL,
    product_uuid          CHAR(36)     NOT NULL,
    option_combination_uuid CHAR(36)   NULL     COMMENT '(P1) 기본 옵션조합 보장 확정 시 NOT NULL로 변경',
    cart_item_uuid        CHAR(36)     NULL     COMMENT '장바구니 주문일 때 원 장바구니 항목 (order.paid 시 장바구니 정리 키)',
    -- 구매 경로 (구 `주문미디어`): 라이브·상품 페이지·숏폼 중 어디서 구매했는지, 상품 단위로 기록
    purchase_channel      VARCHAR(20)  NOT NULL DEFAULT 'PRODUCT_PAGE' COMMENT 'PRODUCT_PAGE | LIVE | SHORTFORM',
    source_content_uuid   CHAR(36)     NULL     COMMENT 'LIVE = lives.live_uuid, SHORTFORM = shortforms.public_id, PRODUCT_PAGE = NULL',
    source_content_title  VARCHAR(100) NULL     COMMENT '구매 당시 라이브/숏폼 제목 스냅샷 (원본 삭제 대비)',
    product_name          VARCHAR(200) NOT NULL COMMENT '스냅샷',
    option_name           VARCHAR(200) NULL     COMMENT '스냅샷',
    product_summary       VARCHAR(255) NULL     COMMENT '스냅샷 (구 상품설명)',
    image_url             VARCHAR(1000) NULL    COMMENT '스냅샷 URL (구 상품이미지 LONG 미디어ID)',
    regular_unit_price    BIGINT       NOT NULL COMMENT '정상가 스냅샷 (구 상품정상가)',
    sale_unit_price       BIGINT       NOT NULL COMMENT '판매가 스냅샷, 서버 재계산 값',
    quantity              INT          NOT NULL,
    line_amount           BIGINT       NOT NULL COMMENT 'sale_unit_price * quantity (구 상품주문금액)',
    coupon_discount_amount BIGINT      NOT NULL DEFAULT 0 COMMENT '이 상품에 배분된 쿠폰 할인액 (부분 환불 계산 근거)',
    status                VARCHAR(30)  NOT NULL COMMENT 'ORDERED | PAID | CANCEL_REQUESTED | CANCELED | RETURN_REQUESTED | REFUNDED',
    stock_reservation_status VARCHAR(20) NOT NULL DEFAULT 'RESERVED' COMMENT 'RESERVED | CONFIRMED | RELEASED | RESTORED (product-service 재고 예약 추적)',
    cancel_reason         VARCHAR(255) NULL,
    canceled_at           DATETIME(6)  NULL,
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_items_uuid (order_item_uuid),
    KEY idx_order_items_order_shop (order_shop_id),
    KEY idx_order_items_product (product_uuid) COMMENT '상품별 주문 조회',
    KEY idx_order_items_channel (purchase_channel, source_content_uuid, created_at) COMMENT '라이브/숏폼별 구매 확인·기여도 집계',
    CONSTRAINT fk_order_items_order_shop FOREIGN KEY (order_shop_id) REFERENCES order_shops (id),
    CONSTRAINT ck_order_items_quantity CHECK (quantity > 0),
    CONSTRAINT ck_order_items_price CHECK (sale_unit_price >= 0 AND regular_unit_price >= sale_unit_price),
    CONSTRAINT ck_order_items_line CHECK (line_amount = sale_unit_price * quantity),
    CONSTRAINT ck_order_items_discount CHECK (coupon_discount_amount BETWEEN 0 AND line_amount),
    CONSTRAINT ck_order_items_channel CHECK (
        (purchase_channel = 'PRODUCT_PAGE' AND source_content_uuid IS NULL)
        OR (purchase_channel IN ('LIVE', 'SHORTFORM') AND source_content_uuid IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='주문 상품';

-- 4. 주문 적용 쿠폰 (구 쇼핑몰별주문내역의 쿠폰 컬럼 분리) — 쿠폰은 coupon-service 단일 담당
CREATE TABLE IF NOT EXISTS order_coupons (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    order_id              BIGINT       NOT NULL,
    order_shop_id         BIGINT       NULL     COMMENT '쇼핑몰 쿠폰이면 해당 쇼핑몰 주문, 주문 전체 쿠폰이면 NULL',
    coupon_uuid           CHAR(36)     NOT NULL COMMENT 'coupon-service 쿠폰 원본 UUID 스냅샷 (coupons.public_id)',
    issued_coupon_uuid    CHAR(36)     NOT NULL COMMENT '회원이 받은 쿠폰 UUID (user_coupons.public_id, 예약·확정·해제 키)',
    issuer_type           VARCHAR(20)  NOT NULL COMMENT '스냅샷 (coupon_issuers.issuer_type: PLATFORM | SELLER)',
    coupon_name           VARCHAR(100) NOT NULL COMMENT '스냅샷',
    coupon_description    VARCHAR(500) NULL     COMMENT '스냅샷 (구 쿠폰상세설명)',
    discount_type         VARCHAR(10)  NOT NULL COMMENT 'FIXED | PERCENT 스냅샷',
    fixed_discount_amount BIGINT       NULL     COMMENT '정액 할인 금액(원) 스냅샷, 정률이면 NULL',
    discount_rate         DECIMAL(5,2) NULL     COMMENT '정률(%) 스냅샷, 소수 둘째 자리까지, 정액이면 NULL',
    max_discount_amount   BIGINT       NULL     COMMENT '정률 최대 할인액(원) 스냅샷, 상한이 없거나 정액이면 NULL',
    minimum_order_amount  BIGINT       NOT NULL DEFAULT 0 COMMENT '최소 주문금액(원) 스냅샷',
    discount_amount       BIGINT       NOT NULL COMMENT '실제 적용 할인액 (구 쿠폰할인적용금액)',
    reservation_status    VARCHAR(20)  NOT NULL DEFAULT 'RESERVED' COMMENT 'RESERVED | CONFIRMED | RELEASED | RESTORED',
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_coupons_issued (order_id, issued_coupon_uuid),
    KEY idx_order_coupons_order_shop (order_shop_id),
    CONSTRAINT fk_order_coupons_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_order_coupons_order_shop FOREIGN KEY (order_shop_id) REFERENCES order_shops (id),
    CONSTRAINT ck_order_coupons_discount CHECK (
        discount_amount >= 0 AND minimum_order_amount >= 0
        AND ((discount_type = 'FIXED' AND fixed_discount_amount > 0
              AND discount_rate IS NULL AND max_discount_amount IS NULL)
          OR (discount_type = 'PERCENT' AND fixed_discount_amount IS NULL
              AND discount_rate > 0 AND discount_rate <= 100
              AND (max_discount_amount IS NULL OR max_discount_amount > 0))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='주문 적용 쿠폰';

-- 5. 동기 보상 실패 재시도 (AGENTS 4-0 1-2: 주문 생성 중 재고·쿠폰 release Feign 실패 시 기록)
--    주문이 저장되지 않은 상태에서도 기록해야 하므로 orders FK 없음
CREATE TABLE IF NOT EXISTS order_compensations (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    compensation_uuid     CHAR(36)     NOT NULL,
    order_uuid            CHAR(36)     NOT NULL COMMENT '예약에 사용한 주문 UUID (멱등 키)',
    target_service        VARCHAR(30)  NOT NULL COMMENT 'PRODUCT_STOCK | COUPON',
    action                VARCHAR(20)  NOT NULL DEFAULT 'RELEASE',
    request_payload       JSON         NOT NULL COMMENT '재시도할 요청 본문',
    status                VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING | SUCCEEDED | GAVE_UP',
    retry_count           INT          NOT NULL DEFAULT 0,
    next_retry_at         DATETIME(6)  NULL,
    last_error            VARCHAR(1000) NULL,
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_comp_uuid (compensation_uuid),
    UNIQUE KEY uk_order_comp_target (order_uuid, target_service, action),
    KEY idx_order_comp_retry (status, next_retry_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='동기 보상(release) 실패 재시도';

-- 6. order 모듈 Outbox — 토픽 order.events, eventType: OrderCreated / OrderPaid / OrderCancelRequested / OrderCanceled / OrderDeliveryUpdated
--    OrderCanceled 는 PaymentFailed / PaymentCanceled 수신 후에만 발행 (재고·쿠폰 해제 신호). 계약: docs/order_event_contract.md
CREATE TABLE IF NOT EXISTS order_outbox (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    event_id              CHAR(36)     NOT NULL COMMENT 'EventEnvelope.eventId',
    event_type            VARCHAR(50)  NOT NULL,
    aggregate_type        VARCHAR(30)  NOT NULL COMMENT 'ORDER',
    aggregate_uuid        CHAR(36)     NOT NULL COMMENT 'order_uuid (Kafka key)',
    topic                 VARCHAR(100) NOT NULL,
    payload               JSON         NOT NULL COMMENT 'EventEnvelope 직렬화 본문',
    status                VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING | PUBLISHED | FAILED',
    retry_count           INT          NOT NULL DEFAULT 0,
    next_retry_at         DATETIME(6)  NULL,
    last_error            VARCHAR(1000) NULL,
    occurred_at           DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    published_at          DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_outbox_event (event_id),
    KEY idx_order_outbox_relay (status, next_retry_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='order 모듈 Outbox';

-- 7. order 모듈 수신 이벤트 멱등 처리 (PaymentApproved / PaymentFailed / PaymentCanceled / PaymentCancelFailed, 회원 탈퇴)
CREATE TABLE IF NOT EXISTS order_processed_events (
    event_id              CHAR(36)     NOT NULL,
    event_type            VARCHAR(50)  NOT NULL,
    processed_at          DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='order 모듈 수신 이벤트 멱등 로그';

-- 8. 반품 신청 (쇼핑몰 묶음 단위). 거절된 뒤 다시 신청하면 새 행이 생긴다.
--    주문·배송 상태는 orders·order_shops가 가지고, 이 테이블은 신청 내용과 처리 이력을 가진다.
CREATE TABLE IF NOT EXISTS order_returns (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    return_uuid           CHAR(36)     NOT NULL,
    order_uuid            CHAR(36)     NOT NULL,
    order_shop_uuid       CHAR(36)     NOT NULL,
    shop_uuid             CHAR(36)     NOT NULL COMMENT '판매자 반품 목록 조회용',
    account_uuid          CHAR(36)     NOT NULL COMMENT '신청한 구매자',
    status                VARCHAR(20)  NOT NULL COMMENT 'REQUESTED | APPROVED | REJECTED | COMPLETED',
    reason_code           VARCHAR(30)  NOT NULL COMMENT 'CHANGE_OF_MIND | SIZE_COLOR (구매자 귀책) | DEFECT_SELLER | WRONG_DELIVERY | DAMAGED',
    reason_detail         VARCHAR(500) NULL,
    pickup_method         VARCHAR(20)  NOT NULL COMMENT 'COURIER_PICKUP | SELF_SEND',
    driver_message        VARCHAR(100) NULL,
    return_fee            BIGINT       NOT NULL DEFAULT 0 COMMENT '구매자 귀책 왕복 배송비 기록. 부분 환불 지원 전까지 환불액에서 빼지 않는다',
    reject_reason         VARCHAR(255) NULL,
    requested_at          DATETIME(6)  NOT NULL,
    decided_at            DATETIME(6)  NULL     COMMENT '판매자 승인·거절 시각',
    completed_at          DATETIME(6)  NULL     COMMENT '환불 완료 시각',
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_returns_uuid (return_uuid),
    KEY idx_order_returns_order_shop (order_shop_uuid, status),
    KEY idx_order_returns_shop_status (shop_uuid, status, requested_at),
    CONSTRAINT ck_order_returns_fee CHECK (return_fee >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='반품 신청';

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
CREATE TABLE IF NOT EXISTS payments (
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
CREATE TABLE IF NOT EXISTS payment_transactions (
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
CREATE TABLE IF NOT EXISTS payment_outbox (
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
CREATE TABLE IF NOT EXISTS payment_processed_events (
    event_id              CHAR(36)     NOT NULL,
    event_type            VARCHAR(50)  NOT NULL,
    processed_at          DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='payment 모듈 수신 이벤트 멱등 로그';

-- 5. 승인 중(PROCESSING)에 받은 주문 취소 요청 — 승인이 끝나면 스케줄러가 이어서 처리한다 (P-12)
CREATE TABLE IF NOT EXISTS payment_pending_cancels (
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
