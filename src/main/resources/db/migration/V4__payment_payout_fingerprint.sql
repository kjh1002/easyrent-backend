ALTER TABLE `payments`
  ADD COLUMN `payout_fingerprint` varchar(64) DEFAULT NULL;
