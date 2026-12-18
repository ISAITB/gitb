ALTER TABLE `conformancecertificates` ADD COLUMN `include_test_details` TINYINT NOT NULL DEFAULT 0;
ALTER TABLE `conformanceoverviewcertificates` ADD COLUMN `include_test_details` TINYINT NOT NULL DEFAULT 0;
