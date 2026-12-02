-- Community permissions allowing organisation users to use internal messages and to comment on test sessions.
-- Both are enabled by default to keep the behaviour of existing communities unchanged.
ALTER TABLE `communities` ADD COLUMN `allow_internal_messages` TINYINT DEFAULT 1 NOT NULL;
ALTER TABLE `communities` ADD COLUMN `allow_session_comments` TINYINT DEFAULT 1 NOT NULL;
