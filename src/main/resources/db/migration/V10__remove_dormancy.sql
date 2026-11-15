-- 휴면 계정 기능 폐지: 휴면 회원은 정상으로 되돌리고 휴면 안내 알림·템플릿을 지운다.
UPDATE users SET status = 'ACTIVE' WHERE status = 'DORMANT';
DELETE FROM notifications WHERE notification_type = 'DORMANCY';
DELETE FROM notification_templates WHERE notification_type = 'DORMANCY';
-- users.dormancy_notice_sent_at 컬럼은 남겨 둔다 — 무중단 순차 배포 중 구버전 노드가 아직 읽는다. 다음 마이그레이션에서 DROP.
