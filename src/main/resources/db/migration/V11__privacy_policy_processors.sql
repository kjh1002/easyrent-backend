-- 개인정보 처리방침: 빠진 수탁자(빅스페이먼츠·Cloudflare)와 국외 이전 고지 추가.
-- 약관은 최초 1회만 시드되므로 운영 DB 는 여기서 갱신한다(이미 반영돼 있으면 no-op).
UPDATE `terms_agreements`
SET `content` = REPLACE(`content`, '- 수탁자: Google LLC(Gemini API) / 위탁업무: 임대차 계약서 등 문서 분석 보조', CONCAT('- 수탁자: Google LLC(Gemini API) / 위탁업무: 임대차 계약서 등 문서 분석 보조', CHAR(10), '- 수탁자: 빅스페이먼츠 / 위탁업무: 임대인(수취인) 계좌 송금 처리', CHAR(10), '- 수탁자: Cloudflare, Inc. / 위탁업무: 웹 트래픽 중계 및 보안(공격 차단)', CHAR(10), '', CHAR(10), '5-1) 개인정보의 국외 이전', CHAR(10), '', CHAR(10), '회사는 서비스 제공을 위해 다음과 같이 개인정보의 처리를 국외 사업자에게 위탁(이전)합니다.', CHAR(10), '', CHAR(10), '- 이전받는 자: Google LLC(Gemini API) / 이전 국가: 미국 / 이전 항목: 이용자가 등록한 임대차 계약서 등 증빙 문서에 포함된 정보 / 이전 목적: 문서 분석 보조 / 이전 일시 및 방법: 문서 등록 시 암호화된 통신망을 통해 전송 / 보유·이용 기간: 위탁 목적 달성 시까지(수탁자 정책에 따름)', CHAR(10), '- 이전받는 자: Cloudflare, Inc. / 이전 국가: 미국 등 수탁자의 데이터센터 소재 국가 / 이전 항목: 접속 IP 주소, 접속 기록 / 이전 목적: 웹 트래픽 중계 및 보안 / 이전 일시 및 방법: 서비스 접속 시 암호화된 통신망을 통해 전송 / 보유·이용 기간: 위탁 목적 달성 시까지(수탁자 정책에 따름)', CHAR(10), '', CHAR(10), '이용자는 고객센터를 통해 국외 이전을 거부할 수 있으며, 이 경우 해당 기능 또는 서비스의 이용이 제한될 수 있습니다.'))
WHERE `code` = 'PRIVACY' AND `content` NOT LIKE '%개인정보의 국외 이전%';

-- 코드(TermsContent)에는 이미 반영됐지만 운영 DB 에 남아 있던 수탁자 문구 정리:
-- 푸시(FCM)는 사용하지 않으므로 삭제, 솔라피 위탁업무는 실제 발송 범위로 갱신.
UPDATE `terms_agreements`
SET `content` = REPLACE(`content`, CONCAT('- 수탁자: Google LLC(Firebase Cloud Messaging) / 위탁업무: 푸시 알림(FCM 등) 발송', CHAR(10)), '')
WHERE `code` = 'PRIVACY';

UPDATE `terms_agreements`
SET `content` = REPLACE(`content`,
  '- 수탁자: 주식회사 누리고(Solapi) / 위탁업무: 본인확인 SMS 발송',
  '- 수탁자: 주식회사 누리고(Solapi) / 위탁업무: 본인확인 SMS, 카카오 알림톡, 광고성 정보(문자) 발송')
WHERE `code` = 'PRIVACY' AND `content` NOT LIKE '%카카오 알림톡, 광고성 정보(문자) 발송%';
