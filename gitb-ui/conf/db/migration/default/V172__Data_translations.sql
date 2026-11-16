CREATE TABLE `datatranslations` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `entity_type` varchar(50) COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `entity_id` varchar(100) COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `field_name` varchar(100) COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `language` varchar(10) COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `value` longtext COLLATE utf8mb4_0900_ai_ci NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `dt_unique_idx` (`entity_type`,`entity_id`,`field_name`,`language`),
  KEY `dt_type_language_idx` (`entity_type`,`language`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
