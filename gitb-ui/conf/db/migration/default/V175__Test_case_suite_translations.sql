-- Whether the test suite of the test case declares suite-level translation bundles (set on every deployment of the test case).
-- It lets the test engine skip the lookup of the test suite definition for the (vast majority of) test cases that do not need it.
-- Metadata-only change (no table rebuild).
ALTER TABLE `testcases` ADD COLUMN `suite_translations` TINYINT(1) NOT NULL DEFAULT 0, ALGORITHM=INSTANT;
