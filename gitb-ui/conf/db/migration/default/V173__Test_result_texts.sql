CREATE TABLE `testresulttexts` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `hash` char(64) COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `texts` longtext COLLATE utf8mb4_0900_ai_ci NOT NULL,
  -- Last time the set was used by a new session or confirmed as still referenced (see the cleanup of unused sets).
  `last_used` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `trt_hash_idx` (`hash`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Metadata-only change (no table rebuild). Deliberately no index or foreign key: nothing looks up sessions by text set.
ALTER TABLE `testresults` ADD COLUMN `texts_id` bigint DEFAULT NULL, ALGORITHM=INSTANT;
