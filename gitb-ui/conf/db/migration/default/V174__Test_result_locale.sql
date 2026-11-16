-- The language of the test session (null: the default language, as for sessions recorded before this column existed).
-- Metadata-only change (no table rebuild). Deliberately no index: nothing looks up sessions by language.
ALTER TABLE `testresults` ADD COLUMN `locale` varchar(16) DEFAULT NULL, ALGORITHM=INSTANT;
