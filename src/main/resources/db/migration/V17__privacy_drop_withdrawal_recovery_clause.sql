UPDATE `terms_agreements`
SET `content` = REPLACE(
  `content`,
  '3-2. 회원탈퇴 시 계정 복구를 위하여 이름·휴대전화번호·이메일을 탈퇴일로부터 30일간 보관한 후 파기합니다.\n\n',
  '')
WHERE `code` = 'PRIVACY';

UPDATE `withdrawal_logs`
SET `phone` = NULL, `email` = NULL, `name` = NULL
WHERE `phone_hmac` IS NOT NULL;
