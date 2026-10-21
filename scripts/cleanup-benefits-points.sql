-- 신규 가입 혜택·친구 초대 보상·포인트 제도 종료(2026-10)에 따른 데이터 정리.
-- 운영 전 1회 실행. 테이블·컬럼은 유지하고 데이터만 비운다. 실행 후 앱을 재시작하면
-- HomeInitializer / BenefitEventInitializer 가 종료 카드를 제외한 시드를 다시 넣는다.
-- (약관 본문은 이 스크립트 범위 밖 — TermsAgreementInitializer 가 재시작 시 POINT_POLICY 만 비활성화한다.)

-- 포인트: 잔액 0, 적립·사용 내역 삭제
UPDATE users SET point_balance = 0;
DELETE FROM points;

-- 혜택 지급 이력(가입·초대 1회 보장용)
DELETE FROM benefit_grants;

-- 신규 가입 첫 결제 쿠폰·친구 초대 쿠폰 발급분 (카탈로그 행은 비활성 상태로 유지)
DELETE FROM user_coupons
WHERE coupon_id IN (SELECT id FROM coupons WHERE coupon_code IN ('SIGNUP_FEE_29', 'INVITE_FEE_10'));

-- 홈·혜택존 카드: 비우면 재시작 시 시드가 다시 채운다
DELETE FROM benefit_events;
DELETE FROM home_benefits;

-- FAQ 에 포인트 질문이 남아 있으면 확인 후 수동 삭제
SELECT id, question FROM faqs WHERE question LIKE '%포인트%' OR answer LIKE '%포인트%';
