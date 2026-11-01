ALTER TABLE `contracts`
  ADD COLUMN `lease_verified` bit(1) NOT NULL DEFAULT b'0',
  ADD COLUMN `business_verified` bit(1) NOT NULL DEFAULT b'0',
  ADD COLUMN `extension_verified` bit(1) NOT NULL DEFAULT b'0';

UPDATE `contracts`
   SET lease_verified = b'1',
       business_verified = b'1',
       extension_verified = b'1'
 WHERE review_stage IN ('AUTO_PASSED', 'MANUAL_APPROVED');
