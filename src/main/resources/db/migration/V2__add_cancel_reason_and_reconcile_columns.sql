-- V1(IF NOT EXISTS)은 이미 있던 테이블을 건너뛰므로, 기존 DB에 없던 컬럼을 여기서 추가한다.
-- MySQL에는 ADD COLUMN IF NOT EXISTS 가 없어 information_schema 로 확인하고 없을 때만 실행한다.

-- orders: 처리 중인 취소 요청 사유 (#152)
SET @ddl = (
  SELECT IF(COUNT(*) = 0,
    'ALTER TABLE orders ADD COLUMN cancel_reason VARCHAR(30) NULL COMMENT ''처리 중인 취소 요청 사유 BUYER_REQUEST | SELLER_REQUEST | COUPON_RESERVATION_RELEASED | INVENTORY_RESERVATION_RELEASED | USER_WITHDRAWN | SELLER_APPROVED_RETURN. OrderCanceled.reason으로 보냄, 완료 시 NULL'' AFTER cancel_request_uuid',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'orders' AND column_name = 'cancel_reason');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- payment_transactions: PG 결과 보정 확인 횟수 (#148)
SET @ddl = (
  SELECT IF(COUNT(*) = 0,
    'ALTER TABLE payment_transactions ADD COLUMN reconcile_count INT NOT NULL DEFAULT 0 COMMENT ''보정에서 토스 조회로 결과를 확인한 횟수 (최대 10)'' AFTER succeeded_at',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'payment_transactions'
    AND column_name = 'reconcile_count');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- payment_transactions: 다음 보정 확인 시각 (#148)
SET @ddl = (
  SELECT IF(COUNT(*) = 0,
    'ALTER TABLE payment_transactions ADD COLUMN next_reconcile_at DATETIME(6) NULL COMMENT ''다음 보정 확인 시각. NULL이면 바로 대상'' AFTER reconcile_count',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'payment_transactions'
    AND column_name = 'next_reconcile_at');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
