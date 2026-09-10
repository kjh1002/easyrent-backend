-- Easyrent DB 초기화 스크립트
-- 사용법: mysql -u root -p < scripts/drop-database.sql
-- 또는: mysql -u root -p0000 easyrent < scripts/drop-database.sql

-- FK 제약으로 인해 순서 중요: 자식 테이블 먼저 삭제
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS admin_logs;
DROP TABLE IF EXISTS withdrawal_logs;
DROP TABLE IF EXISTS user_coupons;
DROP TABLE IF EXISTS terms_user;
DROP TABLE IF EXISTS TermsUser;
DROP TABLE IF EXISTS terms_agreements;
DROP TABLE IF EXISTS TermsAgreements;
DROP TABLE IF EXISTS refunds;
DROP TABLE IF EXISTS points;
DROP TABLE IF EXISTS notifications;
DROP TABLE IF EXISTS payments;
DROP TABLE IF EXISTS contracts;
DROP TABLE IF EXISTS coupons;
DROP TABLE IF EXISTS users;

SET FOREIGN_KEY_CHECKS = 1;
