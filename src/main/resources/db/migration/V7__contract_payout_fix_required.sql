ALTER TABLE `contracts`
  ADD COLUMN `payout_fix_required` bit(1) NOT NULL DEFAULT b'0';
