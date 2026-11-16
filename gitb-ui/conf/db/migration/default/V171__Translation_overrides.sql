CREATE TABLE `translationoverrides` (
  `language` varchar(10) COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `content` longtext COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `baseline` longtext COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `updated_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`language`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
