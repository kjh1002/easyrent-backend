-- 관리자 처리기록에 접속지 IP 추가 (접속기록 필수 항목)
ALTER TABLE admin_logs ADD COLUMN ip_address varchar(45) DEFAULT NULL;

-- 법정 보존 기간(5년) 만료 후 계약 개인정보 파기 시각
ALTER TABLE contracts ADD COLUMN pii_destroyed_at datetime(6) DEFAULT NULL;
