ALTER TABLE `specifications` ADD COLUMN `is_archived` TINYINT DEFAULT 0 NOT NULL;
-- For actors the effective status (the actor's own setting or that of its specification) and the actor's own setting.
ALTER TABLE `actors` ADD COLUMN `is_archived` TINYINT DEFAULT 0 NOT NULL;
ALTER TABLE `actors` ADD COLUMN `is_actor_archived` TINYINT DEFAULT 0 NOT NULL;
ALTER TABLE `conformancesnapshotspecifications` ADD COLUMN `is_archived` TINYINT DEFAULT 0 NOT NULL;
ALTER TABLE `conformancesnapshotactors` ADD COLUMN `is_archived` TINYINT DEFAULT 0 NOT NULL;
