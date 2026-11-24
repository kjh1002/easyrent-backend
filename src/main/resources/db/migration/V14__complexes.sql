CREATE TABLE `complexes` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `name` varchar(100) NOT NULL,
  `address` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_complexes_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE `contracts`
  ADD COLUMN `complex_id` bigint(20) DEFAULT NULL,
  ADD KEY `idx_contracts_complex` (`complex_id`),
  ADD CONSTRAINT `fk_contracts_complex` FOREIGN KEY (`complex_id`) REFERENCES `complexes` (`id`);

ALTER TABLE `admin_account`
  ADD COLUMN `complex_id` bigint(20) DEFAULT NULL,
  ADD CONSTRAINT `fk_admin_account_complex` FOREIGN KEY (`complex_id`) REFERENCES `complexes` (`id`);
