-- The additional (non-default) languages enabled for a community, as a comma-separated list of language codes. The Test Bed default
-- language always applies and is never recorded. A missing value means that only the Test Bed default language is available.
-- Metadata-only change (no table rebuild).
ALTER TABLE `communities` ADD COLUMN `languages` VARCHAR(255) NULL, ALGORITHM=INSTANT;
