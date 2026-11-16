-- 운영 스위치 테이블. 값만 바꾸면 배포 없이 기능을 켜고 끈다.
CREATE TABLE IF NOT EXISTS `app_settings` (
  `setting_key` VARCHAR(64) NOT NULL,
  `setting_value` VARCHAR(255) NOT NULL,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`setting_key`)
);

-- 선정산(당일 송금, 주말·공휴일·연휴 결제) 중단. 다시 켜려면:
--   UPDATE app_settings SET setting_value = 'true' WHERE setting_key = 'presettlement_enabled';
INSERT INTO `app_settings` (`setting_key`, `setting_value`) VALUES ('presettlement_enabled', 'false')
ON DUPLICATE KEY UPDATE `setting_value` = `setting_value`;
