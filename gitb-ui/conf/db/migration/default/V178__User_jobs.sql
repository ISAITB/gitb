-- Jobs that users trigger from the UI and that run in the background (e.g. report generation, data exports). The
-- record only tracks ownership and status: the job's work is held in memory and its result (or error) is a file in the
-- job's folder of the temp folder. Jobs are deleted when retrieved, when expired and when their user is deleted.
CREATE TABLE `userjobs` (
  `id` char(36) COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `user_id` bigint NOT NULL,
  `job_type` smallint NOT NULL,
  `status` smallint NOT NULL,
  `created_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `completed_at` timestamp NULL DEFAULT NULL,
  -- The name of the downloaded file (for jobs producing a file).
  `result_name` varchar(254) COLLATE utf8mb4_0900_ai_ci DEFAULT NULL,
  `result_content_type` varchar(254) COLLATE utf8mb4_0900_ai_ci DEFAULT NULL,
  -- The HTTP status with which the result is returned (that of the error response for failed jobs).
  `result_status` smallint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `uj_user_idx` (`user_id`),
  CONSTRAINT `uj_fk_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
