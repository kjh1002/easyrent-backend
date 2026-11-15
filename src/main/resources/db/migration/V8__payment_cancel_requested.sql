ALTER TABLE `payments`
  ADD COLUMN `cancel_requested_at` datetime(6) DEFAULT NULL;

-- 정책 문구: 약관/FAQ 는 최초 1회만 시드되므로 운영 DB 는 여기서 갱신한다 (문구가 이미 수정돼 일치하지 않으면 no-op).
UPDATE `terms_agreements`
SET `content` = REPLACE(`content`,
  '- 환불 소요기간은 카드사 정책에 따라 영업일 기준 평균 3~7일 가량 소요될 수 있습니다.',
  CONCAT('- 환불 소요기간은 카드사 정책에 따라 영업일 기준 평균 3~7일 가량 소요될 수 있습니다.', CHAR(10), '- 결제대행사(PG사) 사정으로 취소가 즉시 처리되지 않는 경우 취소 요청으로 접수되며, PG사 정책에 따라 영업일 기준 3~5일 소요될 수 있습니다. 취소 요청이 접수된 결제는 수취인에게 송금되지 않습니다.'))
WHERE `code` = 'REFUND_POLICY' AND `content` NOT LIKE '%취소 요청으로 접수%';

UPDATE `faqs`
SET `content` = CONCAT(`content`, ' PG사 사정으로 취소가 즉시 처리되지 않으면 취소 요청으로 접수되며, PG사 정책에 따라 영업일 기준 3~5일 소요될 수 있습니다.')
WHERE `title` = '결제 취소는 언제까지 가능한가요?' AND `content` NOT LIKE '%취소 요청으로 접수%';
