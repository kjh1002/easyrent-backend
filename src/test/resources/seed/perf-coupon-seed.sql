-- 성능 측정용 시드 데이터
-- 시나리오: 누적 유저 1000명, 만료 1일 전 쿠폰 10종, 각 쿠폰을 user 1~50번이 보유 (총 500 UserCoupon)
-- 신규 로직: 500건 발송 / 기존 로직: 10000건 발송 → 20배 차이

-- 기존 데이터 정리 (재실행 안전)
DELETE FROM user_coupons;
DELETE FROM coupons;
DELETE FROM notifications;
DELETE FROM users WHERE email LIKE 'perf%@test.com';

-- ========================================
-- 0) [HISTORICAL] 누락된 템플릿 추가 워크어라운드
--    - 과거 NotificationInitializer는 COUPON_EXPIRE_SOON만 생성하고
--      스케줄러가 찾는 COUPON_EXPIRE_1DAY는 누락된 상태였음
--    - §11에서 NotificationInitializer가 캐노니컬 시드로 직접 만들도록 수정됨
--    - 이 INSERT는 WHERE NOT EXISTS 가드로 이제 사실상 no-op이지만,
--      과거 perf DB가 SOON-only 상태에서도 측정 가능하도록 안전망으로 유지
-- ========================================
INSERT INTO notification_templates (
  template_code, template_name, notification_type, title, message,
  available_variables, is_active, description, created_at, updated_at
)
SELECT 'COUPON_EXPIRE_1DAY', '쿠폰 만료 1일 전', 'COUPON_EXPIRE',
       '쿠폰 {couponName}이 곧 만료됩니다',
       '{couponName} 쿠폰이 {expireDate}에 만료됩니다.',
       '{"couponName":"쿠폰명","expireDate":"만료일"}',
       TRUE, '성능측정용', NOW(), NOW()
WHERE NOT EXISTS (
  SELECT 1 FROM notification_templates WHERE template_code = 'COUPON_EXPIRE_1DAY'
);

-- ========================================
-- 1) 유저 1000명 생성
-- ========================================
INSERT INTO users (
  email, name, phone, provider, provider_id, point_balance, deleted, role,
  notification_payment_3days, notification_payment_1day,
  notification_payment_complete, notification_payment_fail, notification_payment_change,
  notification_coupon_expire, notification_event, notification_announcement, notification_marketing,
  signup_completed, device_token,
  created_at, updated_at
)
WITH RECURSIVE seq(n) AS (
  SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 1000
)
SELECT
  CONCAT('perf', n, '@test.com'),
  CONCAT('유저', n),
  CONCAT('010', LPAD(n, 8, '0')),
  'KAKAO',
  CONCAT('perf_provider_', n),
  0,
  FALSE,
  'USER',
  TRUE, TRUE, TRUE, TRUE, TRUE,
  TRUE,           -- notification_coupon_expire = ON
  TRUE, TRUE, FALSE,
  TRUE,
  CONCAT('fcm_test_token_', n),
  NOW(), NOW()
FROM seq;

-- ========================================
-- 2) 쿠폰 10개 생성 (내일 만료)
-- ========================================
INSERT INTO coupons (
  coupon_code, coupon_name, discount_type, discount_value,
  min_order_amount, valid_from, valid_until, used_count, is_active,
  created_at, updated_at
)
WITH RECURSIVE seq(n) AS (
  SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 10
)
SELECT
  CONCAT('PERF_CPN_', n),
  CONCAT('성능테스트쿠폰', n),
  'PERCENT',
  10.00,
  0,
  NOW(),
  DATE_ADD(NOW(), INTERVAL 1 DAY) + INTERVAL n HOUR, -- 내일 + n시간 (모두 tomorrow 범위 내)
  0,
  TRUE,
  NOW(), NOW()
FROM seq;

-- ========================================
-- 3) UserCoupon 발급: 각 쿠폰을 user 1~50번에게만 (500건)
-- ========================================
INSERT INTO user_coupons (user_id, coupon_id, status, valid_until, created_at, updated_at)
SELECT
  u.id, c.id, 'ISSUED', c.valid_until, NOW(), NOW()
FROM users u
CROSS JOIN coupons c
WHERE u.email LIKE 'perf%@test.com'
  AND CAST(SUBSTRING(u.email, 5, LOCATE('@', u.email) - 5) AS UNSIGNED) <= 50
  AND c.coupon_code LIKE 'PERF_CPN_%';

-- ========================================
-- 검증 출력
-- ========================================
-- SELECT (SELECT COUNT(*) FROM users WHERE email LIKE 'perf%@test.com') AS users,
--        (SELECT COUNT(*) FROM coupons WHERE coupon_code LIKE 'PERF_CPN_%') AS coupons,
--        (SELECT COUNT(*) FROM user_coupons) AS user_coupons;
-- 예상: 1000 / 10 / 500
