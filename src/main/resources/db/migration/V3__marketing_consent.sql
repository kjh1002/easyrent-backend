-- 광고성 정보 수신 동의 (정보통신망법 제50조) — 동의 시각·2년 재확인 안내 시각 추가 + 기존 데이터 정리.

ALTER TABLE `users`
  ADD COLUMN `marketing_agreed_at` datetime(6) DEFAULT NULL,
  ADD COLUMN `marketing_reconfirm_notice_sent_at` datetime(6) DEFAULT NULL;

-- 1) 광고성 수신 미동의 사용자는 쿠폰 만료·이벤트 알림을 끈다 (동의 없이 광고가 나가던 상태 정리)
UPDATE `users`
   SET notification_coupon_expire = b'0',
       notification_event = b'0'
 WHERE notification_marketing IS NULL OR notification_marketing = b'0';

-- 2) 동의 중인 사용자는 가입 시 약관 동의 시각을 동의일로 백필 (2년 재확인 기준일)
UPDATE `users` u
  JOIN `terms_agreements` t ON t.code = 'MARKETING'
  JOIN `terms_user` tu ON tu.users_id = u.id AND tu.terms_agreements_id = t.id AND tu.agree = b'1'
   SET u.marketing_agreed_at = tu.agreed_at
 WHERE u.notification_marketing = b'1'
   AND u.marketing_agreed_at IS NULL;

-- 3) 약관 명칭 변경
UPDATE `terms_agreements`
   SET title = '광고성 정보 수신 동의'
 WHERE code = 'MARKETING';
