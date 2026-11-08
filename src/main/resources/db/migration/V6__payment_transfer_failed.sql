ALTER TABLE `payments`
  ADD COLUMN `transfer_failed_at` datetime(6) DEFAULT NULL,
  ADD COLUMN `transfer_fail_reason` varchar(200) DEFAULT NULL;
