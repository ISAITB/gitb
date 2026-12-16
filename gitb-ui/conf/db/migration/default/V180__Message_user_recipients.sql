-- Community permission allowing organisation users to send internal messages within their own organisation.
ALTER TABLE `communities` ADD COLUMN `allow_organisation_messages` TINYINT DEFAULT 1 NOT NULL;

-- A message delivery is either addressed to a whole organisation or to one of its users. The "personal" flag is kept
-- separately from the user reference, so that a personal delivery remains personal after its user has been deleted.
ALTER TABLE `messagerecipients` ADD COLUMN `personal` TINYINT DEFAULT 0 NOT NULL;
ALTER TABLE `messagerecipients` ADD COLUMN `recipient_user_id` BIGINT DEFAULT NULL;
ALTER TABLE `messagerecipients` ADD COLUMN `recipient_user_name_snapshot` varchar(254) DEFAULT NULL;
ALTER TABLE `messages` ADD COLUMN `single_recipient_user_name_snapshot` varchar(254) DEFAULT NULL;

CREATE UNIQUE INDEX `msgrec_unique_user_idx` ON `messagerecipients` (`message_id`, `recipient_id`, `recipient_user_id`);
DROP INDEX `msgrec_unique_idx` ON `messagerecipients`;
CREATE INDEX `msgrec_user_idx` ON `messagerecipients` (`recipient_user_id`);
ALTER TABLE `messagerecipients` ADD CONSTRAINT `msgrec_fk_recipient_user` FOREIGN KEY (`recipient_user_id`) REFERENCES `users`(`id`);
