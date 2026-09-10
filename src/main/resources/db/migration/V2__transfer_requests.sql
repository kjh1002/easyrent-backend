-- 빅스페이먼츠 이체(지급대행) 등록 추적 테이블.
-- 결제 1건당 이체 1건을 등록하고, 결과 웹훅(bigs_request_id + client_note 매칭)으로 상태를 확정한다.
-- 수취 계좌번호·예금주 등 PII 는 저장하지 않는다 — 원본은 contracts(암호화) 쪽.
CREATE TABLE `transfer_requests` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `payment_id` bigint(20) NOT NULL,
  `bigs_request_id` varchar(64) NOT NULL,
  `client_note` varchar(50) NOT NULL,
  `amount` decimal(15,0) NOT NULL,
  `bank_code` varchar(3) NOT NULL,
  `reserved_transfer_at` datetime(6) DEFAULT NULL,
  `status` varchar(20) NOT NULL,
  `transfer_transaction_id` varchar(100) DEFAULT NULL,
  `fail_reason` varchar(255) DEFAULT NULL,
  `certificate_url` varchar(2048) DEFAULT NULL,
  `resolved_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_transfer_requests_bigs_request_id` (`bigs_request_id`),
  KEY `idx_transfer_requests_payment_id` (`payment_id`),
  CONSTRAINT `fk_transfer_requests_payment` FOREIGN KEY (`payment_id`) REFERENCES `payments` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
